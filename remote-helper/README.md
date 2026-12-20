# Compatibilidade do controle remoto

Complemento local para a CVTE SMART_TV Hi3751V350 / Hi3751V352E_DMO com Android 14. Preserva o CleanYourTV instalado e os dados do Netflix.

## Retorno à TV digital na versão 1.7

Na placa testada, a tela azul apareceu quando o aplicativo da TV abriu o canal analógico 1. A lista tinha oito canais digitais e nenhum analógico. Ao selecionar um canal digital, o sintonizador voltou a indicar sinal normal. O motivo da troca inicial ainda é desconhecido.

Ao abrir a tela inicial, o complemento verifica se a entrada anterior era a TV digital. Quando a tela inicial dá lugar diretamente à TV, ele espera 1,8 segundo pela escolha da entrada e verifica o resultado uma vez. Se a TV abriu no analógico (0), a última fonte de TV registrada continua sendo o digital (21) e a TV ainda tem o foco, o complemento pede ao aplicativo da fabricante que retome o digital com `sourceid=21`. A escolha do canal continua a cargo da TV.

A verificação vale para as teclas Home, Netflix e YouTube e para o ícone Televisão. Outra janela, uma tecla durante a espera ou a tela desligada cancelam a tentativa. O complemento preserva o HDMI e as escolhas feitas no seletor de entradas. Se a TV já estiver no digital e perder o sinal, o complemento não troca de canal. A verificação funciona sem o Mac, sem permissões adicionais, sem busca de canais e sem consultas periódicas.

Para validar, comece em um canal digital com imagem. Use o mesmo botão para abrir e fechar o menu, primeiro com Home, depois com cada botão de mídia. Repita escolhendo Televisão com OK. Confira o número do canal e a imagem após cada retorno. A presença da tela da TV, sozinha, não confirma a sintonia.

O teste local reproduz as combinações de entrada sem alterar uma TV. Execute nesta pasta com JDK 17.

```sh
mkdir -p build/tests
javac --release 17 -d build/tests src/br/com/casatv/remote/ReturnPath.java test/ReturnPathTest.java
java -cp build/tests br.com.casatv.remote.ReturnPathTest
```

## Navegação na Netflix

O Netflix `com.netflix.mediaclient` 9.13.0 instalado neste aparelho oferece a interface móvel. Na tela de perfis, o foco de teclado entra no GridView, mas as setas e OK deixam os perfis sem seleção. O complemento escolhe elementos clicáveis da árvore de acessibilidade, mostra uma borda branca, move a seleção por posição e executa `ACTION_CLICK` ao apertar OK. Voltar continua sendo tratado pelo aplicativo. A árvore e a borda são usadas apenas enquanto o Netflix está em primeiro plano. Os demais aplicativos recebem as teclas normalmente.

Na versão 1.5, quando um botão largo fica logo abaixo da seleção, a diferença entre os centros horizontais tem menos peso. Nos detalhes de um título, isso permite chegar a **Assistir** pela seta para baixo, mesmo quando **Minha lista** está alinhada com a seleção duas linhas abaixo.

### Rolagem do catálogo na versão 1.6

A Netflix 9.13 organiza o catálogo em uma lista vertical com fileiras horizontais. O Android omitia a lista vertical da árvore de acessibilidade. Com `flagIncludeNotImportantViews`, o complemento consegue pedir à lista que role para trás quando se aperta ↑ na primeira fileira visível. A seleção acompanha a coluna e prioriza os filmes enquanto houver outra fileira. Ao sair dos detalhes com Voltar, o complemento procura a mesma capa se ela ainda estiver visível. A referência da capa fica em memória e é descartada ao sair da Netflix.

Para conferir o resultado, escolha uma capa no meio da primeira fileira, desça seis fileiras e suba seis. A seleção deve percorrer os mesmos filmes ao contrário. Repita perto da borda direita. Abra os detalhes com OK e pressione Voltar. Verifique se a seleção retorna à mesma capa. Repita o teste após atualizar a Netflix, pois a organização das telas pode mudar.

Com a recuperação habilitada, o componente restaura `com.gathin.tvhome/.InputKeyService` e seu próprio serviço após os eventos de partida, atualização do pacote, retorno da tela e abertura do launcher. A restauração é habilitada explicitamente na instalação. Executa uma verificação por evento, preserva os outros serviços da lista e não usa intervalos periódicos, rede ou servidor. Ao encerrar forçadamente o launcher, o Android retira seu serviço da lista de acessibilidade. O complemento consegue repô-lo quando o usuário abre o launcher novamente. A confirmação após reinício e com o controle físico deve acompanhar cada instalação.

O gerenciador de memória `com.hisilicon.rmservice` deste firmware executa `am force-stop` em serviços de terceiros, inclusive após a partida. Isso foi observado nos registros do aparelho durante a validação. Desde a versão 1.2, o complemento usa o nome de processo `com.cvte.tv.focushelper`, já protegido por `KillWhiteList` em `/vendor/etc/hi_lowram_config.xml`, e conserva o pacote próprio `br.com.casatv.remote`. O instalador confere essa entrada e a ausência do pacote nativo homônimo. A configuração aplica-se à placa e ao firmware verificados. Ela dispensa alterações em arquivos do sistema e no gerenciador de memória.

## Recuperação a partir da versão 1.4

A CVTE trata a ação Home como uma alternância entre o canal e a tela inicial. A versão 1.3 tratava as teclas físicas 1118 e 1119 em dois serviços ao mesmo tempo. Ao sair do canal, a segunda ação reabria a TV imediatamente. Na versão 1.4, o serviço do launcher tem prioridade. O complemento só abre a tela inicial quando o Android retirou `InputKeyService` da lista. Na configuração testada, ambos os códigos precisam ter o destino `home` em `app_keys`.

O botão Power aciona outra rotina do firmware, além do gerenciador de memória. Ela encerra o complemento na entrada em espera e remove a sua permissão ativa de acessibilidade. Por isso, o perfil CVTE do instalador principal aplica [a integração de retorno](launcher-wake.patch). Ao ligar a tela ou voltar ao início, o launcher verifica se o complemento está ausente da lista. Com `restore_key_services` ligado e as assinaturas dos dois pacotes iguais, ele envia uma solicitação explícita de recuperação. O complemento exige `WRITE_SECURE_SETTINGS` do remetente e verifica sua própria opção de recuperação antes de agir.

O instalador do complemento atualiza apenas o Controle Casa TV. Para instalações anteriores, a recuperação após Power requer também a integração no código da tela inicial. Em uma tela personalizada, mantenha o código e os recursos da sua versão e aplique as alterações de `launcher-wake.patch` nela, preservando a chave original. O instalador principal usa o tema público. Reinstalá-lo pode substituir um tema personalizado.

A recuperação depende de pelo menos um componente disponível. Se os dois forem encerrados juntos, use Home para reabrir o launcher. Se um pacote for desativado, a assinatura mudar ou o firmware retirar as permissões, revise a instalação.

## Atalhos opcionais do tema porta-retrato

Na placa testada, a Netflix para Android TV (`com.netflix.ninja` 10.0.6 e 13.2.5) mostrou o erro −13. A versão 13.2.5 também falhou com os dois serviços personalizados desligados. A alternativa testada usa o aplicativo Android da Netflix já instalado e o controle por setas. A interface continua sendo a edição móvel. Em outra TV, verifique primeiro se a edição de TV funciona.

O [ajuste dos atalhos](atalhos-porta-retrato.patch) destina-se à variante personalizada que já possui `PictureFrameHome` e `openFrameShortcut`. O instalador dos perfis públicos mantém seu próprio tema. Para uma variante compatível, confira o patch com `git apply --check` na raiz do código da tela inicial e aplique-o antes de compilar com a chave original. É possível desfazer o ajuste com `git apply -R` e recompilar.

Na placa Hi3751V350 com Android 9 ou superior, o ícone Netflix abre `com.netflix.mediaclient`. O ícone YouTube dá preferência ao [SmartTube do F-Droid](https://f-droid.org/packages/app.smarttube.fdroid/) (`app.smarttube.fdroid`), um aplicativo independente para Android TV. Se ele estiver indisponível, o atalho tenta o [NewPipe](https://newpipe.net/) e depois o aplicativo original. A tela inicial verifica a assinatura de cada alternativa antes de abri-la. Em outras placas, mantém os destinos originais. As versões oficiais instaladas continuam acessíveis por **Outros**.

Na TV testada, o YouTube do Google exibiu a mensagem de aparelho incompatível nas versões 5.30.340, 6.33.300 e 7.32.301. O SmartTube do F-Droid 32.80 permitiu buscar pelo teclado na tela, assistir, pausar, retomar e voltar aos resultados com as setas, OK e Voltar, sem vincular uma conta. Instale o aplicativo separadamente pela distribuição indicada. O patch não instala aplicativos nem altera o firmware.

Se o aplicativo abrir em outro idioma, no Android 13 ou superior é possível definir português do Brasil só para ele. Substitua `IP` pelo endereço da TV conectada.

```sh
adb -s IP:5555 shell cmd locale set-app-locales app.smarttube.fdroid --user 0 --locales pt-BR
```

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
adb -s IP:5555 shell am broadcast --include-stopped-packages -a br.com.casatv.remote.CONFIGURE -n br.com.casatv.remote/.SetupReceiver --ez enabled false
adb -s IP:5555 shell pm disable-user --user 0 br.com.casatv.remote
```

Para restaurar a lista anterior de acessibilidade, execute o script `restore.sh` gravado no backup dessa instalação. A conta e os dados do Netflix permanecem no pacote original.

`adb shell input keyevent` não passa pelo filtro deste serviço neste firmware. Validar com o controle físico. Para diagnóstico local, `adb shell dumpsys activity service br.com.casatv.remote/.NetflixRemoteService` mostra os alvos navegáveis. Evite publicar essa saída porque ela pode conter nomes dos perfis. Os registros `CasaTVRemote` mostram apenas direção, índice do alvo e sucesso da ação.


## Conferência na TV

1. A partir de um canal, aperte a tecla Netflix e espere a tela inicial estabilizar. Aperte de novo para voltar ao canal. Faça o mesmo com YouTube.
2. Desligue pelo Power, espere cerca de 20 segundos e ligue de novo. Repita a sequência e teste INPUT.
3. Abra a Netflix pelo ícone. Na edição móvel, confira a borda, setas, OK e Voltar. A edição de TV usa a navegação nativa.
4. Reinicie o Android e repita os testes. O modo de espera e a reinicialização têm comportamentos diferentes neste firmware.
