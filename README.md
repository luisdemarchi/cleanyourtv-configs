# CleanYourTV — perfis para Android TV

Configuração da tela inicial para instalar em outras TVs com **Android TV ou Google TV**. Usa o [CleanYourTV](https://github.com/Gathin23/cleanyourtv) com um patch pequeno, aplicado sobre a revisão em `upstream-revision.txt`.

| Perfil | Tela inicial | Onde usar |
| --- | --- | --- |
| `generic` | Prime Video · Apple TV · Disney+ / Outros | Ponto de partida para outras marcas. Mantém Wi-Fi, Entradas e Configurações do Android no alto. |
| `cvte-hi3751v350` | Prime Video · Apple TV · Disney+ / Televisão · Outros | Perfil preparado na CVTE SMART_TV com Android 14, placa `Hi3751V350` e produto `Hi3751V352E_DMO`. Inclui seletor nativo e configuração do botão INPUT. |

**Outros** abre a biblioteca de apps. O System Tracing fica oculto. Na CVTE, **Televisão** chama o app nativo do fabricante, que retoma a última entrada de TV ou HDMI usada. Samsung com Tizen e LG com webOS não executam este launcher.

## Instalar pelo Mac ou Linux

Tenha Git (2.25+), Python 3 com `venv`, JDK 17 e o SDK do Android (plataforma 34 e Platform Tools). O comando `adb` precisa estar no PATH. Se o SDK estiver fora do local padrão, defina `ANDROID_HOME`.

Ative a depuração ADB na TV. Substitua `IP_DA_TV:5555` pelo endereço e porta da sua TV. Se ela usar depuração sem fio com código, use `adb pair IP:PORTA_DE_PAREAMENTO` antes de conectar à porta de depuração.

```sh
git clone https://github.com/luisdemarchi/cleanyourtv-configs.git
cd cleanyourtv-configs
adb connect IP_DA_TV:5555
adb devices
./setup.sh install IP_DA_TV:5555 generic
```

Na CVTE compatível, troque `generic` por `cvte-hi3751v350`. O instalador compila o APK, tenta definir o CleanYourTV como tela inicial e mantém o launcher de fábrica habilitado. Alguns firmwares bloqueiam a troca de launcher; se a TV oferecer a escolha de app padrão para a tela inicial, selecione o CleanYourTV. Em seguida, aperte Home. Instale os apps de streaming pela loja da TV para os atalhos aparecerem. Uma instalação anterior do CleanYourTV assinada com outra chave precisa de tratamento separado; o script não a desinstala.

## Ajustes específicos da CVTE

- **Tela inicial ao ligar:** o instalador prepara o CleanYourTV para o Android escolhê-lo mesmo antes de liberar os dados do usuário. No aparelho testado, os cinco atalhos apareceram automaticamente após reiniciar, sem apertar Home. O launcher de fábrica continua habilitado.
- **INPUT:** o caminho testado passa rapidamente pela tela inicial antes de abrir o seletor nativo. Isso evitou a tela azul ao passar do Apple TV para a entrada de TV no aparelho testado. Nesse firmware, depois de certos modos de espera, pode ser preciso apertar Home uma vez para reativar o botão INPUT. Esse perfil ativa um serviço de acessibilidade para tratar a tecla e concede `WRITE_SECURE_SETTINGS`, uma permissão ampla usada pelo launcher para restaurar o serviço.
- **Netflix e YouTube no controle** acionam a função Home da CVTE testada. No canal ou em um aplicativo, abrem a tela inicial. Na tela inicial, voltam à televisão.
- **Seletor experimental:** `EXPERIMENTAL_INPUT=1 ./setup.sh install IP_DA_TV:5555 cvte-hi3751v350` tenta abrir o seletor sem mostrar a tela inicial. A variante foi compilada, mas ainda requer validação com vídeo tocando e o controle físico. Repita a instalação sem a variável para voltar à configuração testada.
- **Pacotes opcionais:** a instalação não desativa apps do sistema. Na CVTE compatível, a lista em [debloat.txt](profiles/cvte-hi3751v350/debloat.txt) desativa três pacotes de publicidade, protetor de tela e feedback. Use `./setup.sh debloat IP_DA_TV:5555 cvte-hi3751v350` para aplicar ou `./setup.sh restore-debloat IP_DA_TV:5555 cvte-hi3751v350` para reativar esses pacotes. Isso não controla anúncios dos apps de streaming ou de todas as partes do firmware.

## Adaptar a outra marca

Comece com `generic` e teste os botões no alto. O atalho **Entradas** depende do seletor disponível no firmware. A tecla física INPUT, o seletor do fabricante e o app que retoma a última entrada mudam conforme o modelo. Para adaptar, compare [o perfil genérico](profiles/generic/config.json) com [o perfil CVTE](profiles/cvte-hi3751v350/config.json). No outro aparelho, identifique os componentes nativos antes de definir `source_panel_service`, `app_keys` e o pacote da Televisão em `dock_apps`. O perfil genérico não aplica o remapeamento, a permissão ou a lista de pacotes da CVTE.

O patch conserva a [licença MIT](LICENSE) do CleanYourTV. Este é um repositório independente de configuração.

## Controle do Netflix móvel e persistência das teclas

O complemento [Controle Casa TV](remote-helper/README.md) acrescenta seleção por setas e OK à Netflix móvel. A versão oficial para Android TV depende de compatibilidade na Play Store do aparelho. O complemento preserva a versão instalada.

O perfil CVTE inclui a recuperação dos botões ao sair do modo de espera. Instale o complemento separadamente com a mesma chave de assinatura da tela inicial. Para manter uma tela inicial personalizada, veja as instruções do complemento antes de reinstalar o perfil.
