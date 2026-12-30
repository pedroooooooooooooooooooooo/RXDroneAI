# RXDroneAI FPV 0.9.1

Visor Android para a câmera Wi-Fi do LYZRC L900 Pro SE. Ao conectar, a imagem abre em tela cheia. Os números RX e tela mostram quantos quadros chegaram e quantos quadros distintos foram desenhados na última janela de medição.

[Baixar APK 0.9.1](./RXDroneAI-FPV-0.9.1.apk?raw=true) · [SHA-256](SHA256.txt) · [Certificado](docs/assinatura.txt)

## Instalar e conectar

1. Instale o APK no Android 8 ou posterior. O pacote usa o mesmo certificado da edição 0.9.0 publicada nesta branch e o código de versão passou de 6 para 7.
2. Para o teste de bancada, mantenha os motores desligados, feche o RxDrone original e conecte o celular ao Wi-Fi da câmera. Aceite permanecer na rede sem internet.
3. Abra o visor e toque em **Conectar**. A primeira instalação pede 25 FPS à câmera. Se a negociação de vídeo falhar, o visor tenta o perfil de 15 FPS. Preferências de taxa já salvas continuam valendo. Em **Controles → Salvar meta**, escolha a taxa para a próxima conexão.
4. Em **Sair tela cheia → Vídeo**, ajuste nitidez, redução de ruído, brilho, contraste, saturação e proporção. **Ajustar** preserva todo o quadro. **Preencher** recorta o centro. Em **Controles**, consulte FPS de recepção, decodificação e desenho, dados JPEG por segundo e tempo local. O replay de PCAP permite diagnóstico offline.

## Imagem e Wi-Fi

O canal de controle da câmera usa TCP 3333 e o vídeo JPEG usa TCP 2229. Ambos abrem sockets na rede Wi-Fi compatível com 192.168.80.1. Durante a sessão ao vivo o visor solicita ao Android o modo Wi-Fi de baixa latência (Android 10+) ou alto desempenho (Android 8–9) e libera essa solicitação ao sair. A taxa recebida depende da câmera, do firmware e da rede.

O decodificador mantém até um quadro aguardando processamento. O filtro adaptativo trabalha na luminância e limita a nitidez aos valores locais de cor. Quando a área de exibição coincide com o alvo de processamento, sem recorte nem correção de cor, a GPU desenha em uma passagem. Se o telefone ficar para trás ou atingir temperatura severa, o visor passa a desenhar diretamente da textura original.

Esta edição concentra o app na visualização e no diagnóstico. Estúdio, captura de fotos, gravação MP4, inferência de IA e referência GPS ficam fora do APK. A documentação dos recursos da edição anterior está disponível no [README da 0.9.0](https://github.com/pedroooooooooooooooooooooo/RXDroneAI/blob/04f243ca6021e3ebe4127d30de5c755aaada6b31/README.md).

## Compilação e verificação

Use JDK 17, SDK Android 35, Build Tools 35.0.0 e o wrapper Gradle 8.9. Execute `./gradlew :app:lintDebug :app:assembleDebug`. Para reproduzir o empacotamento do APK distribuído, defina `ANDROID_HOME` e execute `bash build-local.sh`. O script usa a chave indicada por `RX_TEST_KEY` e aceita a senha em `RX_KEY_PASSWORD`. Outra chave resulta em um certificado diferente.

- Android Lint passou de 4 erros e 34 avisos na base para 0 erros e 24 avisos. Restaram 20 avisos de internacionalização, dois de versões de SDK duplicadas no manifesto e no Gradle, um de orientação de tela e um de configuração de backup.
- A câmera simulada passou em 118 verificações CTP, incluindo pedido de 25 FPS, confirmação a 25 ou a 15 FPS e recusa. Em loopback com JPEG sintético 1280×720, chegaram 50/50 quadros a 25,00 FPS, 60/60 a 30,00 FPS e 120/120 a 60,00 FPS. Executar `tests/run-camera.sh` e `tests/run-rate.sh` com um arquivo de registros de entrada.
- A JVM passou em 134 verificações de diagnóstico temporal, 3.019 de opções e geometria e 22 de fluidez e concorrência. Executar os scripts `tests/run-frame-timing.sh`, `tests/run-options.sh` e `tests/run-performance.sh`.
- No Mesa llvmpipe, o teste sintético preservou bordas e campos de cor e reduziu o desvio padrão do padrão de ruído de 3,092 para 2,442. O passe adaptativo 1280×720 → 1920×1080 mediu p50 de 26,39 ms e p95 de 85,13 ms em 30 amostras sincronizadas. Executar `python3 tests/test_upscale_egl.py --benchmark`.
- Referência física para validação: Moto Edge 50 Fusion com L900 Pro SE. A instalação, os 25 FPS sustentados, o efeito do bloqueio Wi-Fi e a latência câmera–tela ainda exigem medição nesse conjunto.

## Referências

A ficha do RxDrone descreve prévia ao vivo, foto, gravação e funções de voo. A análise comunitária do L900 menciona Wi-Fi de 5 GHz e taxa nominal de 25 FPS. Essas fontes orientam a escolha da meta; a confirmação e a taxa de chegada são medidas separadamente. Não foi possível verificar vídeos do YouTube ou tópicos de fórum nesta revisão.

- [RxDrone no Google Play](https://play.google.com/store/apps/details?id=com.rxmap.rxdrone)
- [Análise do L900 Pro SE no Drone Friendly](https://dronefriendly.com.br/v01/lyzrc-l900-pro-se-4k/)
- [Documentação de câmera Wi-Fi da JieLi](https://doc.zh-jieli.com/AC79/zh-cn/release_v1.0.3/project_template/wifi_camera/index.html)
