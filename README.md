# RXDroneAI FPV 0.9.3

Visor Android para a câmera Wi-Fi do LYZRC L900 Pro SE. Ao conectar, a imagem abre em tela cheia. Os números RX e tela mostram quantos quadros chegaram e quantos quadros distintos foram desenhados na última janela de medição.

[Baixar APK 0.9.3](./RXDroneAI-FPV-0.9.3.apk?raw=true) · [SHA-256](SHA256.txt) · [Certificado](docs/assinatura.txt)

## Instalar e conectar

1. Instale o APK no Android 8 ou posterior. O pacote usa o mesmo certificado da edição 0.9.2 publicada nesta branch e o código de versão passou de 8 para 9.
2. Para o teste de bancada, mantenha os motores desligados, feche o RxDrone original e conecte o celular ao Wi-Fi da câmera. Aceite permanecer na rede sem internet.
3. Abra o visor e toque em **Conectar**. A primeira instalação pede 25 FPS à câmera. Se a negociação de vídeo falhar, o visor tenta o perfil de 15 FPS. Preferências de taxa já salvas continuam valendo. Em **Controles → Salvar meta**, escolha a taxa para a próxima conexão.
4. Em **Sair tela cheia → Vídeo**, ajuste nitidez, redução de ruído, brilho, contraste, saturação e proporção. **Ajustar** preserva todo o quadro. **Preencher** recorta o centro. Em **Controles**, consulte FPS de recepção, decodificação e desenho, dados JPEG por segundo e tempo local. O replay de PCAP permite diagnóstico offline.

## Fotografar e filmar

Com um quadro recente na tela, toque em **Foto** para salvar o JPEG da câmera em `Pictures/RX Drone AI`. Toque em **Gravar** e toque novamente para finalizar o MP4 em `Movies/RX Drone AI`. Os dois botões ficam disponíveis também em tela cheia. A gravação usa a resolução recebida, os tempos reais de chegada e um encoder separado da prévia. Em **Vídeo**, escolha H.264 ou, em aparelhos compatíveis, H.265 por hardware, e ajuste a qualidade da gravação. A galeria recebe o arquivo depois da finalização.

Em **Controles → Última gravação**, consulte o caminho do último MP4 publicado, a resolução, a contagem de amostras escritas e o FPS médio calculado a partir de seus timestamps. O painel separa as substituições na fila do gravador dos descartes por tempo. Esses contadores cobrem apenas o gravador no telefone. Se a última tentativa falhar, a mensagem de erro fica disponível no painel, inclusive depois de reabrir o app.

A gravação tolera variações de chegada de até um quarto de período em relação ao próximo quadro esperado e preserva os timestamps aceitos. Após uma pausa, a cadência recomeça na chegada do quadro seguinte. Em bancada, uma sequência de 101 timestamps com intervalos alternados de 32 e 48 ms resultou em 51 aceitos pela versão 0.9.2 e 101 pela 0.9.3.

Em **Controles**, use a análise visual local por IA, pause a prévia, reproduza uma captura PCAP ou marque uma referência de pouso com o GPS do celular. Pausar a prévia durante uma gravação mantém o encoder recebendo quadros. Desconexão, saída do aplicativo, mudança de resolução e temperatura severa solicitam a finalização da gravação. A localização precisa é solicitada ao marcar o ponto.

Para recursos de voo específicos do fabricante, encerre a sessão e toque em **Controles → Abrir RxDrone do fabricante**. O botão aparece quando o aplicativo oficial está instalado e acessível. Seguimento por GPS, órbita e rotas continuam no aplicativo do fabricante. O Estúdio de edição foi removido.

## Imagem e Wi-Fi

O canal de controle da câmera usa TCP 3333 e o vídeo JPEG usa TCP 2229. Ambos abrem sockets na rede Wi-Fi compatível com 192.168.80.1. Durante a sessão ao vivo o visor solicita ao Android o modo Wi-Fi de baixa latência (Android 10+) ou alto desempenho (Android 8–9) e libera essa solicitação ao sair. A taxa recebida depende da câmera, do firmware e da rede.

O decodificador mantém até um quadro aguardando processamento. O filtro adaptativo trabalha na luminância e limita a nitidez aos valores locais de cor. Quando a área de exibição coincide com o alvo de processamento, sem recorte nem correção de cor, a GPU desenha em uma passagem. Se o telefone ficar para trás ou atingir temperatura severa, o visor passa a desenhar diretamente da textura original.

O painel de controles exibe o sinal da rede selecionada em dBm quando o Android fornece o valor. Se a transmissão já entregou quadros e sofre uma interrupção, a primeira reconexão conserva a taxa pedida. Uma negociação que falha antes de entregar vídeo ainda permite o retorno ao perfil de 15 FPS. O alcance real e a estabilidade da conexão dependem do rádio nas duas pontas e das condições do local.

## Compilação e verificação

Use JDK 17, SDK Android 35, Build Tools 35.0.0 e o wrapper Gradle 8.9. Execute `./gradlew :app:lintDebug :app:assembleDebug`. Para reproduzir o empacotamento do APK distribuído, defina `ANDROID_HOME` e execute `bash build-local.sh`. O script usa a chave indicada por `RX_TEST_KEY` e aceita a senha em `RX_KEY_PASSWORD`. Outra chave resulta em um certificado diferente.

- Android Lint e compilação de depuração executados com SDK 35. O APK distribuído foi verificado com apksigner e zipalign.
- A bateria de mídia passou por 1.125 verificações com 253 JPEGs sintéticos, incluindo dimensões, fim da imagem e timestamps. O pacote contém o encoder, o publicador de mídia, o modelo LiteRT e a biblioteca nativa ARM64.
- Em loopback TCP chegaram 50/50 JPEGs a 25,00 FPS, 60/60 a 30,00 FPS e 120/120 a 60,00 FPS. Essas taxas foram medidas na revisão 0.9.2. A negociação CTP, as recusas e a política de reconexão têm cobertura em `tests/run-camera.sh`.
- Passaram 3.020 verificações de opções de vídeo, 134 de diagnóstico temporal e 22 de fluidez e concorrência. No Mesa llvmpipe, o shader preservou bordas e cor uniforme no ensaio sintético e reduziu o desvio padrão do padrão de ruído de 3,092 para 2,442.
- ADB não listou aparelhos. Foto na galeria, finalização MP4 via MediaCodec, GPS e inferência no Moto Edge 50 Fusion, taxa sustentada, latência ponta a ponta e alcance com o L900 seguem pendentes de teste físico.

## Referências

A ficha do RxDrone descreve prévia ao vivo, foto, gravação e funções de voo. A análise comunitária do L900 menciona Wi-Fi de 5 GHz e taxa nominal de 25 FPS. Essas fontes orientam a escolha da meta; a confirmação e a taxa de chegada são medidas separadamente. Não foi possível verificar vídeos do YouTube ou tópicos de fórum nesta revisão.

- [RxDrone no Google Play](https://play.google.com/store/apps/details?id=com.rxmap.rxdrone)
- [Análise do L900 Pro SE no Drone Friendly](https://dronefriendly.com.br/v01/lyzrc-l900-pro-se-4k/)
- [Documentação de câmera Wi-Fi da JieLi](https://doc.zh-jieli.com/AC79/zh-cn/release_v1.0.3/project_template/wifi_camera/index.html)
