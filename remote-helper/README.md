# Compatibilidade do controle remoto

Complemento local para a CVTE SMART_TV Hi3751V350 / Hi3751V352E_DMO com Android 14. Preserva o CleanYourTV instalado e os dados do Netflix.

O Netflix `com.netflix.mediaclient` 9.13.0 instalado neste aparelho oferece a interface móvel. Na tela de perfis, o foco de teclado entra no GridView, mas as setas e OK deixam os perfis sem seleção. O complemento escolhe elementos clicáveis da árvore de acessibilidade, mostra uma borda branca, move a seleção por posição e executa `ACTION_CLICK` ao apertar OK. Voltar continua sendo tratado pelo aplicativo. A árvore e a borda são usadas apenas enquanto o Netflix está em primeiro plano. Os demais aplicativos recebem as teclas normalmente.

O componente também restaura `com.gathin.tvhome/.InputKeyService` e seu próprio serviço após os eventos de partida, atualização do pacote, retorno da tela e abertura do launcher. A restauração é habilitada explicitamente na instalação. Executa uma verificação por evento, preserva os outros serviços da lista e não usa intervalos periódicos, rede ou servidor. Ao encerrar forçadamente o launcher, o Android retira seu serviço da lista de acessibilidade. O complemento consegue repô-lo quando o usuário abre o launcher novamente. Se o próprio complemento for desativado ou forçadamente parado, o Android pode impedir sua execução. A confirmação após reinício e com o controle físico deve acompanhar cada instalação.

## Compilar

SDK Android 34, build-tools 34.0.0 e JDK 17. Defina `ANDROID_HOME` e `JAVA_HOME` quando necessário. O script usa `~/.android/debug.keystore` por padrão. Para repetir atualizações com outra chave compatível, use `TV_HELPER_KEYSTORE`.

```sh
bash build.sh
```

## Instalar e desativar

Conecte a TV com `adb connect IP:5555`. A instalação verifica a placa e salva o estado anterior na pasta privada `backups/`, ignorada no Git.

```sh
bash install.sh IP:5555
```

Para interromper a recuperação automática, sem apagar contas ou dados, execute o comando abaixo usando o endereço da TV.

```sh
adb -s IP:5555 shell am broadcast -a br.com.casatv.remote.CONFIGURE -n br.com.casatv.remote/.SetupReceiver --ez enabled false
adb -s IP:5555 shell pm disable-user --user 0 br.com.casatv.remote
```

Para restaurar a lista anterior de acessibilidade, execute o script `restore.sh` gravado no backup dessa instalação. A conta e os dados do Netflix permanecem no pacote original.

`adb shell input keyevent` não passa pelo filtro deste serviço neste firmware. Validar com o controle físico. Para diagnóstico local, `adb shell dumpsys activity service br.com.casatv.remote/.NetflixRemoteService` mostra os alvos navegáveis. Evite publicar essa saída porque ela pode conter nomes dos perfis. Os registros `CasaTVRemote` mostram apenas direção, índice do alvo e sucesso da ação.
