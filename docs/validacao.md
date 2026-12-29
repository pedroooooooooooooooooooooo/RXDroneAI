# Validação técnica — 29/12/2026

## Evidências reais

PCAP fornecido pelo operador. SHA-256 bc0f9ac218ddbd9628785482cb02b0c242e7076ecfcf32b8145268cffadff34b. Duração total aproximada 123,7 s. A conexão TCP de vídeo teve SYN e SYN-ACK presentes, tráfego de aplicação no sentido drone → telefone, sem payload cliente → drone. O pacote capturado não comprova que o canal possa iniciar isoladamente: outros canais do aplicativo original já estavam ativos. A revisão 0.6.1 acrescenta exclusivamente a sinalização de câmera CTP TCP 3333 observada; outros canais (inclusive de voo) não foram implementados.

- IP observado: 192.168.80.1, TCP 2229.
- 9.462.224 bytes reagrupados no sentido de vídeo, sem lacuna de sequência TCP encontrada no trecho completo.
- 253 registros completos, prefixo observado de 20 bytes, tipo 2, contador crescente, comprimento little-endian, dois campos zerados. JPEG com bytes de preenchimento após EOI. Um registro parcial ao final foi descartado.
- Todos os 253 JPEGs decodificaram para 1280×720. Intervalo entre o primeiro e último registro completo: 44,05 s. Taxa de chegada aproximada 5,74 quadros/s. Não representa a taxa máxima da câmera ou a latência fim a fim.
- Detalhes de transporte e formato são evidência experimental local, não documentação oficial do fabricante.
- O cliente de vídeo não envia payload nessa porta. A sessão CTP tem lista fixa de mensagens de câmera. Nenhum comando físico, tentativa de alterar firmware ou contorno de recusa.

## Resultados

PCAP RAW-IP: 253 JPEGs decodificados, tempo JVM 1.64 s (inclui validação de todos os pixels).
OK: 1321 verificações; 253 registros TCP, cliente sem payload, limites, truncamento.

INFO: Created TensorFlow Lite XNNPACK delegate for CPU.
IA LiteRT CPU x86_64 — 13 quadros reais, p50 14.3 ms; p95 35.3 ms, 6 escores >=0,50 (sem ground truth).
Renderer de teste: llvmpipe (LLVM 19.1.7, 256 bits)
GLSL: 13 quadros reais, FBO 1920×1080, dupla passagem e orientação verificada; diferença média para bilinear 0.28/255.
Tempo do shader no Mesa software (não Moto G54): p50 14.2 ms, p95 64.1 ms.

A execução do shader real foi feita em contexto EGL/Mesa llvmpipe por software x86-64, não na GPU do Moto G54. Validação de framebuffer 1920 × 1080 e segunda passagem, 13 quadros da captura. A inferência LiteRT CPU foi executada em 13 quadros reais; seis escores acima de 0,50 não são medida de precisão, pois não há anotação de referência. Medições não incluem decodificação Android, upload de textura ou atraso de rede.

SDK Android 35: compilação Java, D8, link AAPT2, empacotamento e assinatura v2/v3 aprovados. Manifesto, atividade inicial, ABIs arm64-v8a e x86_64, alinhamento ZIP 16 KB e alinhamento ELF ARM64 conferidos. Não foi executado Android completo nem emulador nesta sessão. A compilação via Gradle não foi ensaiada. O APK exige teste de instalação, conexão, codec/JNI, GPU e temperatura no equipamento. Não se declara compatibilidade física.

O certificado de teste e o SHA-256 do APK ficam em assinatura.txt e SHA256.txt. Não há chave privada, capturas ou imagens pessoais neste ZIP.

## Plano de bancada

1. Primeiro reproduzir o PCAP na edição nova e confirmar imagem, alternância FHD, IA e ausência de quadros antigos.
2. Fechar RxDrone e PCAPdroid, conectar Wi-Fi do drone sem internet; tentar recepção com negociação de câmera CTP.
3. Se não chegar imagem, registrar a mensagem. A versão 0.6.1 apresenta a etapa da falha. Não enviar pacotes de comando para contornar.
4. Comparar estabilidade, FPS recebido/exibido, tempo da análise e estado térmico por períodos controlados. Meta de engenharia: preservar a cadência da fonte e não exceder o orçamento por quadro. Não considerar o modo de bancada um sistema de assistência certificado.

## Revisão 0.6.1 — correção da inicialização

O erro da edição 0.6 foi confirmado no PCAP: a conexão TCP de vídeo foi estabelecida após a negociação CTP e antes de OPEN_RT_STREAM; a edição antiga não solicitava a abertura da transmissão. A captura mostra:
- APP_ACCESS/NOTIFY, CTP_KEEP_ALIVE, VIDEO_CTRL GET.
- Conexão TCP à porta 2229 e solicitação OPEN_RT_STREAM em TCP 3333; confirmação NOTIFY com 1280×720, formato 0, FPS solicitado 15.
- CTP_KEEP_ALIVE a cada 10 s; CLOSE_RT_STREAM ao encerrar.
- O app não envia ajustes de relógio ou outros tópicos e não acessa o canal de voo.
- Teste em servidor de bancada virtual: 21 verificações aprovadas, inclusive resposta CTP fragmentada, JPEG real, manutenção após 10 s, encerramento e rejeição sem insistência.
- Regressão do parser: 1321 verificações aprovadas, 253 quadros completos.
- APK 0.6.1 (versionCode 2), assinatura v2/v3 verificada e mesmo certificado da 0.6 (versionCode 1).
- Testes de GPU/IA acima são da edição anterior; módulos gráficos e IA não foram modificados nesta revisão.
- Falta teste de instalação/stream físico. A causa provável foi corrigida; não se garante funcionamento real até o ensaio.

## Revisão 0.6.2 — fotografia e gravação local

O usuário confirmou que a transmissão direta da edição 0.6.1 está funcionando no L900 Pro SE. Esta revisão não alterou CameraCtp, Net, CameraStream, PcapVideo, FpvRenderer, VisionAi ou Picture: comparação byte a byte com o ZIP anterior aprovada.

- 1.021 verificações de mídia: 253 quadros JPEG reais aparados em EOI, decodificados e conferidos preservando dimensões; rejeição de JPEG sem EOI; timestamps crescentes com espaçamento real, sem inventar quadros.
- Regressão: 1.321 verificações do parser e 21 verificações de sessão CTP passaram.
- SDK Android 35: compilação, link, D8 e assinatura do APK com versionCode 3; mesmo certificado da 0.6.1.
- Gravação: encoder AVC via MediaCodec Surface + EGL independente, MediaMuxer e MediaStore; saída nativa, sem HUD, sem áudio, sem upscaling na gravação. Foto original.
- Não houve execução do MediaCodec/MediaStore Android real, nem instalação da versão 0.6.2 no telefone. O teste JVM valida os dados de entrada e a lógica temporal, não o MP4 gerado no aparelho. Teste de bancada necessário: conectar, tirar foto, gravar 10 s, parar e abrir ambos na galeria; repetir com perda de conexão e fechamento normal. Verificar carga térmica, FPS FPV e orientação do vídeo.
- Referências: https://developer.android.com/reference/android/media/MediaCodec e https://developer.android.com/reference/android/provider/MediaStore.MediaColumns .

## Revisão 0.6.3 — vídeo avançado e tela cheia

- 3013 verificações de VideoOptions: padrões compatíveis com a 0.6.2, limites dos parâmetros, saída Full HD, fallback térmico, bitrate, 1000 geometrias aleatórias de tela com ajuste/recorte.
- Mesa EGL/software llvmpipe: 13 quadros reais, FBO 1920×1080, diferença média de 0,28/255 frente à interpolação bilinear, orientação verificada. Novas 8 verificações de neutralidade, saturação zero, brilho, contraste, nitidez 0/70%, recorte e estado GL. Shader p50 17,1 ms, p95 58,1 ms (não representa performance do Moto G54).
- IA LiteRT CPU x86_64: 13 quadros reais, p50 17,9 ms, p95 30,9 ms; sem ground truth para precisão.
- Regressão: 1321 parser, 1021 mídia e 21 CTP — todos aprovados. Total 5384 verificações automatizadas contabilizadas (além de inferência/medição acima).
- Comparação byte a byte com a 0.6.2: CameraCtp, Net, CameraStream, PcapVideo, Picture, VisionAi, MediaFiles, MediaTimeline e EncoderGl inalterados. VideoRecorder muda somente parâmetros de formato/seleção do codec; o AVC equilibrado mantém os parâmetros anteriores.
- APK versionCode 4, 0.6.3-bench, assinatura v2/v3 verificada e mesmo certificado da 0.6.2; alinhamento ZIP 16 KB conferido.
- Não há Android/emulador físico neste ambiente. Testar no telefone: entrada/saída de tela cheia, modos Ajustar/Preencher, todos os sliders, persistência após fechar, captura de foto e MP4 AVC; se disponível, HEVC, e reprodução na galeria. A disponibilidade real, desempenho e temperatura dependem do dispositivo.
- Referências: https://developer.android.com/reference/android/media/MediaCodecList e https://developer.android.com/reference/android/media/MediaMuxer .

## Revisão 0.6.4 — fluidez real e ponto de pouso local

Evidência do PCAP fornecido: VIDEO_PARAM anunciou 640×480, formato 0, 15 FPS; OPEN_RT_STREAM aplicado pelo RXDrone original solicitou 1280×720, formato 0, 15 FPS e recebeu confirmação equivalente. A captura continha 253 JPEGs 1280×720, ~5,74 FPS no intervalo observado. O usuário informou 7–14 FPS na prática. Não há evidência de que a câmera física suporte 30 ou 60 FPS. A interface CTP de abertura de stream e parâmetro fps foi documentada publicamente; escolhas são limitadas a 15/30/60, sem alteração de comandos físicos.
- CTP 80 verificações: teste de 15 FPS, solicitação 30 com confirmação 15, solicitação 60 rejeitada, novo teste 15, 60 aceito pelo servidor de teste, autenticação recusada sem insistência, manutenção e encerramento. A regra de fallback é limitada a falha da etapa de stream. Nenhum teste com drone conectado.
- TCP local: 60/60 JPEGs reais, enviados a 30 FPS, recepção medida 30,01 FPS; 120/120 JPEGs reais, enviados a 60 FPS, recepção medida 60,01 FPS. Estes números testam parser/recepção em loopback local, não Wi-Fi, decodificação Android, GPU do telefone ou captura da câmera.
- 22 verificações de algoritmo de adaptação, timestamp a 60 FPS e propriedade de quadros; 10.000 objetos com 4 leitores concorrentes, liberação somente após último leitor. BitmapFactory e demais recursos Android não executados no ambiente.
- 3.015 verificações VideoOptions (dimensões, bitrate conforme taxa, configuração de ruído); 1.321 parser e 1.021 mídia. 253 JPEGs reais na regressão.
- Mesa EGL/software: 13 quadros reais com FBO Full HD, orientação verificada, erro médio 0,28/255 frente a bilinear. Shader p50 17,0 ms e p95 57,8 ms; não representa o celular. O filtro de ruído espacial reduziu o desvio padrão de 1,34 a 0,04 em padrão sintético de baixa amplitude, teste funcional, não indicador de desempenho da câmera. IA LiteRT em 13 quadros reais: p50 17,7 ms, p95 34,2 ms (CPU x86_64).
- GPS de referência: implementação Android com GPS_PROVIDER, permissão precisa, posição recente, precisão informada, confirmação do usuário e armazenamento local. Não usa coordenadas externas, não envia comandos físicos. GPS real ainda não testado.
- APK 0.6.4 versionCode 5, mesma assinatura de desenvolvimento da 0.6.3; assinatura v2/v3, compilação SDK 35, alinhamento ZIP 16 KB.
- Validar no celular: primeiro manter 15 FPS; testar 30 e 60 separadamente com hélices paradas, observando anúncio/confirmação e RX/Dec/Tela. Se a fonte se mantiver a 15, não há como garantir taxa real maior por software sem mudar câmera/firmware; manter perfil estável. Testar gravação, foto, pausa, retomada, GPS, temperatura e reprodução. Não houve ensaio Android físico nesta sessão.
