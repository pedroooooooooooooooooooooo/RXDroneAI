# L900 Pro SE — melhoria visual de bancada (código experimental)

Base: commit 56c33fc3e719a9d243668991caf4b39211d9cb62 da branch feature/cinema-offline-0.6.5.
Esta branch não é a edição integrada 0.8.1: os artefatos dessa versão não estavam acessíveis
e não foi recuperado o projeto completo dela. Não substitui o APK em uso.

## Pesquisa

Fontes comerciais descrevem vídeo frontal 1920x1080, câmera inferior 1280x720, 25 FPS
nominais, Wi-Fi 5 GHz, controle remoto 2,4 GHz e bateria 7,4 V / 2200 mAh.
Há versões de hardware e divergências entre fichas; “4K” anunciado não demonstra
captura de vídeo nativo 4K. O relatório histórico de validação deste repositório
registra JPEG 1280x720 e média de ~5,74 FPS em uma captura. Isso não é
um benchmark atual nem prova o máximo do sensor.

- https://dronefriendly.com.br/v01/lyzrc-l900-pro-se-4k/
- https://www.proaventura.com.br/drones/drone-l900-pro-se-4k-uhd-dual-camera-gps
- https://manuals.plus/ae/3256806851817160
- docs/validacao.md (medições históricas do projeto)

## Alterações

- Cache dos três conjuntos de parâmetros GLSL: localizações de atributos e
  uniforms são consultadas ao vincular o programa/contexto, não a cada draw.
  Reduz o número de chamadas de consulta GL, mas o ganho em ms/FPS no Android
  ainda precisa ser medido.
- Filtro espacial com ponderação pela diferença de cor entre o centro e seus
  quatro vizinhos, para reduzir ruído sem atravessar bordas fortes. Nitidez em
  luminância, com limites locais para evitar halos. Sem reconstrução neural,
  sem quadros intermediários, sem filtro temporal.
- Contagem de quadros distintos por sessão/época/índice e amostra circular de 120
  tempos locais entre recepção e submissão de draw. O p95 é exibido somente com
  imagem recente e pelo menos cinco amostras da sessão/época atuais.
  O p95 não é latência da câmera até a tela: não inclui a parte anterior à
  recepção, e a submissão não garante conclusão de GPU ou scanout.
- Preserva modos original/bilinear e fallback por falha/sobrecarga térmica.
  Não altera protocolo de câmera, Wi-Fi, limites, alertas, controle remoto,
  gravação original, permissões ou lógica de reconnect. Mantém a edição
  experimental de bancada e os componentes de estúdio existentes na branch base.

## Validação local

- FrameTimingTest: 134 verificações aprovadas em JVM (Java source/target 8).
- test_upscale_egl.py: OpenGL ES 2.0 com Mesa llvmpipe, shader compilado e
  vinculado, cor uniforme preservada, limites das amostras locais e bordas
  preservadas, redução de ruído sintético. Desvio padrão 3,092 -> 2,442,
  usando filtro de ruído a 50% e nitidez zero, comparado com shader neutro.
  Não equivale a melhoria medida em cenas do drone, nem comparação de
  performance com o shader anterior.
- Sem Android SDK, chave de assinatura original, APK de 0.8.1 ou dispositivo
  físico no ambiente. Não houve compilação Android/APK nem teste de câmera.
- Não foi medida queda no delay/FPS ponta a ponta. O novo shader tem custo
  aritmético adicional; o ganho de qualidade e desempenho deve ser medido
  no aparelho (Moto Edge 50 Fusion) antes de promover a revisão.
- A gravação permanece na resolução e nos timestamps recebidos. Não foi
  implementado pós-processamento de vídeo nem geração de quadros.

Repetir testes do componente:

    bash tests/run-frame-timing.sh
    python3 tests/test_upscale_egl.py

A segunda prova exige numpy, Mesa EGL e GLESv2. O build Android segue o README
do repositório. Validar com a câmera em bancada, motores desligados, comparando
original vs adaptativo e FPS RX/dec/tela, p95 local, memória e estado térmico.
Não usar revisão experimental para pilotagem.
