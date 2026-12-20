#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
address=${1:?Informe IP:PORTA da TV}
[[ "$address" =~ ^[[:alnum:]._-]+:[0-9]{1,5}$ ]] || exit 2
tv() { adb -s "$address" "$@"; }
[[ "$(tv get-state)" == device ]] || exit 1
device=$(tv shell getprop ro.product.device | tr -d '\r')
product=$(tv shell getprop ro.product.name | tr -d '\r')
[[ "$device:$product" == Hi3751V350:Hi3751V352E_DMO ]] || { echo 'Placa não validada para este remapeamento.' >&2; exit 1; }
ram_config=$(tv shell cat /vendor/etc/hi_lowram_config.xml)
printf '%s\n' "$ram_config" | grep -Eq '<KillWhiteList[[:space:]]+name="com\.cvte\.tv\.focushelper"[[:space:]]*/>' \
    || { echo 'Proteção do processo de foco ausente neste firmware.' >&2; exit 1; }
native_focus=$(tv shell pm list packages --user 0 com.cvte.tv.focushelper | tr -d '\r')
if printf '%s\n' "$native_focus" | grep -Fxq 'package:com.cvte.tv.focushelper'; then
    echo 'O componente de foco do fabricante já está instalado. Verifique a compatibilidade antes de usar este complemento.' >&2
    exit 1
fi
launcher=$(tv shell pm path com.gathin.tvhome | tr -d '\r')
[[ "$launcher" == package:* ]] || { echo 'Instale o CleanYourTV antes deste complemento.' >&2; exit 1; }
backup="backups/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$backup"
chmod 700 "$backup"
tv shell settings list secure > "$backup/secure.txt"
tv shell settings get secure enabled_accessibility_services | tr -d '\r\n' > "$backup/services.txt"
tv shell settings get secure accessibility_enabled | tr -d '\r\n' > "$backup/enabled.txt"
tv pull /sdcard/Android/data/com.gathin.tvhome/files/config.json "$backup/config.json"
python3 - "$address" "$backup" <<'PY'
import pathlib
import shlex
import sys

address, directory = sys.argv[1:]
root = pathlib.Path(directory)
prefix = "adb -s " + shlex.quote(address) + " shell "
lines = ["#!/usr/bin/env bash", "set -euo pipefail"]
lines.append(prefix + "am broadcast -a br.com.casatv.remote.CONFIGURE -n br.com.casatv.remote/.SetupReceiver --ez enabled false")
lines.append(prefix + "pm disable-user --user 0 br.com.casatv.remote")
for key, filename in [("enabled_accessibility_services", "services.txt"), ("accessibility_enabled", "enabled.txt")]:
    value = (root / filename).read_text()
    command = "settings delete secure " + key if value == "null" else "settings put secure " + key + " " + shlex.quote(value)
    lines.append(prefix + shlex.quote(command))
(root / "restore.sh").write_text("\n".join(lines) + "\n")
PY
bash build.sh
tv push build/casa-tv-remote.apk /data/local/tmp/casa-tv-remote.apk
tv shell pm install -r /data/local/tmp/casa-tv-remote.apk
tv shell pm enable --user 0 br.com.casatv.remote
tv shell pm grant br.com.casatv.remote android.permission.WRITE_SECURE_SETTINGS
tv shell am broadcast --include-stopped-packages -a br.com.casatv.remote.CONFIGURE -n br.com.casatv.remote/.SetupReceiver --ez enabled true
tv shell settings get secure enabled_accessibility_services
echo "Backup e reversão em $backup. Valide o controle físico e reinicie para conferir persistência."
