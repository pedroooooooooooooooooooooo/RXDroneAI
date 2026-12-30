# RXDroneAI 0.9.0 no L900 Pro SE

A revisão parte de `c1a4ce6`. O Estúdio e os filtros de edição de fotos foram removidos. A recepção TCP, a negociação CTP, o salvamento de JPEG e o encoder MP4 usam o caminho da versão anterior.

A prévia reutiliza o tamanho de saída e o enquadramento enquanto as dimensões, as opções e o estado térmico permanecem iguais. Ao realocar a textura de saída, o renderer invalida o quadro filtrado anterior. No modo adaptativo, a redução de ruído também modera a nitidez em diferenças de luminância pequenas. O HUD verifica a sessão e a época de reconexão do quadro exibido ao indicar vídeo recente e ao mostrar o p95.

### Ensaios desta revisão

- JVM. Foram aprovadas 134 verificações de temporização, 3.015 de opções e enquadramento e 22 de fluidez e concorrência, incluindo 10.000 quadros simulados com quatro leitores.
- OpenGL ES em Mesa llvmpipe. O shader preservou cor uniforme, bordas e limites locais. No padrão sintético de baixo contraste, com nitidez zero, passar a redução de ruído de 0% para 50% reduziu o desvio padrão de 3,092 para 2,442. O teste também verificou redução de variância com nitidez de 70%.
- Tempo de renderização. Com textura RGB sintética de 1280×720, saída 1920×1080 e opções padrão, cinco desenhos de aquecimento e 30 amostras sincronizadas com `glFinish` produziram p50 de 18,85 ms e p95 de 54,85 ms no llvmpipe. A medição abrange uma passagem do shader, com a textura já carregada. Para repetir, execute `python3 tests/test_upscale_egl.py --benchmark`.
- Mídia. Uma sequência sintética com 253 registros JPEG de 1280×720 passou por 1.021 verificações de dimensões, marcadores e timestamps. A captura PCAP original não estava no checkout.
- Câmera simulada em TCP de loopback. Com JPEG sintético, passaram 80 verificações de sessão CTP, manutenção e recusa explícita. O receptor leu 60/60 e 120/120 registros com chegadas medidas de 29,99 e 59,99 FPS para emissores locais configurados a 30 e 60 FPS, respectivamente.
- Gradle 8.9 e AGP 8.7.3 concluíram a tarefa `:app:assembleDebug` com 33 tarefas executadas.
- O APK entregue foi compilado com JDK 17 e SDK 35 pelo script `build-local.sh`, alinhado e verificado pelo Build Tools 35.0.0. O manifesto e o certificado extraídos do pacote acompanham este relatório em `apk-manifesto.txt` e `assinatura.txt`.

### Referência de dispositivo

O Moto Edge 50 Fusion é a referência para a validação física. Com a aeronave em bancada e os motores parados, comparar os modos Original e Adaptativo com o mesmo replay e depois conferir a transmissão ao vivo. Registrar FPS de recepção, decodificação e exibição, p95 local, temperatura e enquadramento. ADB não listou aparelhos nesta execução. Permanecem sem medição no telefone a fluidez, a aparência do vídeo real, a latência ponta a ponta e a estabilidade térmica.

## Histórico anterior à 0.9.0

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

## Validação histórica da branch anterior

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
