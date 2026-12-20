#!/usr/bin/env bash
set -euo pipefail

root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"

usage() {
  cat <<'HELP'
Uso:
  ./setup.sh install IP:PORTA [generic|cvte-hi3751v350]
  ./setup.sh debloat IP:PORTA cvte-hi3751v350
  ./setup.sh restore-debloat IP:PORTA cvte-hi3751v350

O dispositivo precisa aparecer como "device" em adb devices.
O perfil padrão é generic. A instalação mantém o launcher de fábrica habilitado.
HELP
}

fail() { printf '%s\n' "$*" >&2; exit 1; }

if [[ "$#" == 0 || "$1" == --help || "$1" == -h ]]; then usage; exit 0; fi
[[ "$#" -ge 2 && "$#" -le 3 ]] || { usage >&2; exit 2; }
action=$1
address=$2
profile=${3:-generic}
experimental=${EXPERIMENTAL_INPUT:-0}

case "$action" in install|debloat|restore-debloat) ;; *) fail "Ação desconhecida: $action";; esac
case "$profile" in generic|cvte-hi3751v350) ;; *) fail "Perfil desconhecido: $profile";; esac
if [[ "$action" != install && "$profile" != cvte-hi3751v350 ]]; then
  fail "A lista de pacotes só está disponível para o perfil CVTE."
fi
case "$experimental" in
  0) ;;
  1) [[ "$action:$profile" == install:cvte-hi3751v350 ]] || fail "EXPERIMENTAL_INPUT só está disponível na instalação do perfil CVTE." ;;
  *) fail "EXPERIMENTAL_INPUT deve ser 0 ou 1." ;;
esac
[[ "$address" =~ ^[[:alnum:]._-]+:[0-9]{1,5}$ ]] || fail "Informe o endereço ADB no formato IP:PORTA."

adb_bin="$(command -v adb)" || fail "Instale Android Platform Tools e coloque adb no PATH."
tv() { "$adb_bin" -s "$address" "$@"; }
tv_shell() { tv shell "$@" | tr -d '\r'; }
[[ "$(tv get-state)" == device ]] || fail "Conecte e autorize a TV no ADB antes de continuar."
features="$(tv_shell pm list features)"
if ! printf '%s\n' "$features" | grep -Eq '^feature:android\.(software\.leanback(_only)?|hardware\.type\.television)$'; then
  fail "O dispositivo não se identifica como Android TV ou Google TV."
fi
sdk="$(tv_shell getprop ro.build.version.sdk)"
[[ "$sdk" =~ ^[0-9]+$ && "$sdk" -ge 26 ]] || fail "O launcher requer Android 8 (API 26) ou superior."

profile_dir="$root/profiles/$profile"
if [[ "$profile" == cvte-hi3751v350 ]]; then
  device="$(tv_shell getprop ro.product.device)"
  product="$(tv_shell getprop ro.product.name)"
  [[ "$device:$product" == Hi3751V350:Hi3751V352E_DMO ]] || fail "Este perfil CVTE foi preparado para Hi3751V350 / Hi3751V352E_DMO. Use generic nesta TV."
  for package in com.cvte.tv.setting com.cvte.tv.globalui com.cvte.tv.launcher.haumea; do
    package_path="$(tv_shell pm path "$package")"
    [[ "$package_path" == package:* ]] || fail "Componente CVTE ausente: $package."
  done
fi

if [[ "$action" != install ]]; then
  pm_action=disable-user
  expected='disabled-user'
  if [[ "$action" == restore-debloat ]]; then
    pm_action=enable
    expected='enabled'
  fi
  while IFS= read -r line || [[ -n "$line" ]]; do
    read -r package _ <<< "${line%%#*}"
    [[ -n "$package" ]] || continue
    case "$package" in
      com.cvte.industries|com.cvte.tv.pictorial|com.google.android.feedback) ;;
      *) fail "Pacote fora da lista validada: $package";;
    esac
    installed="$(tv_shell pm list packages --user 0 "$package")"
    if ! printf '%s\n' "$installed" | grep -Fxq "package:$package"; then
      printf 'Ausente: %s\n' "$package"
      continue
    fi
    result="$(tv_shell pm "$pm_action" --user 0 "$package")"
    printf '%s\n' "$result"
    [[ "$result" == "Package $package new state: $expected" ]] || fail "O Android não confirmou a alteração de $package."
  done < "$profile_dir/debloat.txt"
  exit 0
fi

command -v git >/dev/null || fail "Instale Git."
command -v python3 >/dev/null || fail "Instale Python 3 com suporte a venv."
revision="$(< "$root/upstream-revision.txt")"
[[ "$revision" =~ ^[0-9a-f]{40}$ ]] || fail "Revisão do CleanYourTV inválida."
work="$(mktemp -d "${TMPDIR:-/tmp}/cleanyourtv-configs.XXXXXX")"
trap 'rm -rf -- "$work"' EXIT
src="$work/upstream"
git init --quiet "$src"
git -C "$src" sparse-checkout set launcher tools
git -C "$src" remote add origin https://github.com/Gathin23/cleanyourtv.git
git -C "$src" fetch --quiet --depth 1 --no-tags origin "$revision"
git -C "$src" checkout --quiet --detach FETCH_HEAD
[[ "$(git -C "$src" rev-parse HEAD)" == "$revision" ]] || fail "O código baixado não corresponde à revisão fixada."
git -C "$src" apply "$root/launcher.patch"
if [[ "$profile" == cvte-hi3751v350 ]]; then
  git -C "$src" apply "$root/remote-helper/launcher-wake.patch"
fi
python3 -m venv "$src/tools/venv"
"$src/tools/venv/bin/pip" --disable-pip-version-check install -r "$src/tools/requirements.txt"

input=0
direct_boot=false
if [[ "$profile" == cvte-hi3751v350 ]]; then
  input=1
  direct_boot=true
fi
if [[ "$experimental" == 1 ]]; then
  mkdir "$work/theme"
  python3 - "$profile_dir/config.json" "$profile_dir/input-experimental.json" "$work/theme/config.json" <<'PY'
import json
import pathlib
import sys

base, override, output = map(pathlib.Path, sys.argv[1:])
config = json.loads(base.read_text(encoding="utf-8"))
config.update(json.loads(override.read_text(encoding="utf-8")))
output.write_text(json.dumps(config, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
PY
  profile_dir="$work/theme"
fi
export TV_HOST="$address" TV_ADB_BINARY="$adb_bin"
ORG_GRADLE_PROJECT_directBootHome="$direct_boot" STOCK_LAUNCHER=none SKIP_BUILD=0 INPUT_KEY_SERVICE="$input" HOME_KEY_SERVICE=0 \
  RESTORE_KEY_SERVICES="$input" "$src/launcher/build-and-install.sh"
"$src/tools/theme.sh" "$profile_dir"
printf 'Perfil aplicado: %s. Aperte Home no controle para abrir o CleanYourTV.\n' "$profile"
