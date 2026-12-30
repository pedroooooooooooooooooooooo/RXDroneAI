# RX Drone AI FPV 0.9.0

[Baixar APK 0.9.0 assinado](./RXDroneAI-FPV-0.9.0.apk?raw=true) · [SHA-256](SHA256.txt) · [Resultados de bancada](docs/l900-render-diagnostics.md)

Aplicativo independente, gratuito e offline para o LYZRC L900 Pro SE. Repositório público; a licença de distribuição do código original ainda não foi escolhida. As licenças dos componentes de terceiros permanecem aplicáveis.

Esta versão deriva do commit `c1a4ce6` da branch `feature/l900-render-diagnostics`. O pacote é `br.jp.rxfpv`. A chave de desenvolvimento usada em 0.9.0 difere da assinatura do APK 0.6.4 deste repositório. Em um telefone com a versão anterior, o Android exige a remoção do pacote antigo antes da instalação, com perda das preferências locais. O aplicativo RxDrone do fabricante tem outro identificador.

## Usar no Moto Edge 50 Fusion

1. Instale o APK assinado. Mantenha o RxDrone original instalado como referência.
2. Com a aeronave em repouso e motores desligados, feche o RxDrone original, pare o PCAPdroid e conecte o Android ao Wi-Fi da câmera HF GPS5G. Aceite permanecer na rede sem internet.
3. Abra RX Drone AI FPV e escolha Conectar. Confirme que a rede selecionada pertence à sua aeronave. O aplicativo abre a sessão de câmera CTP em 192.168.80.1:3333, solicita a transmissão e recebe JPEGs em TCP 2229. Não usa canais de controle de voo ou telemetria.
4. A tela exibe quadros recentes e a resolução recebida e de processamento. FHD: auto liga o filtro espacial; FHD: off desliga. Em Controles é possível ligar/desligar IA, pausar a prévia, ajustar meta de FPS e definir a referência local de pouso. Parar cancela a sessão. Sair do app também encerra a sessão.
5. Se o vídeo direto não chegar, não tente comandos desconhecidos. Anote a mensagem e mantenha o original. A edição 0.6.1 implementa apenas o subconjunto CTP da câmera observado na captura. Não envia UDP, comandos físicos nem mensagens desconhecidas.
6. Para testar o pipeline sem rede, abra Controles → Reproduzir PCAP e selecione o arquivo PCAPdroid original (RAW IPv4, little-endian). A reprodução é sinalizada REPLAY e usa intervalo aproximado de 174 ms por quadro, não é fluxo ao vivo.

Não use a edição experimental para pilotar. Teste com hélices paradas; ela não substitui o visor original nem os recursos de segurança. O operador confirmou que a recepção da versão 0.6.1 funciona no seu drone. A gravação e a fotografia da 0.6.2 devem ser verificadas no dispositivo físico. As estimativas de objetos não medem distância nem garantem ausência de obstáculos.

## Implementado

- CTP de câmera (APP_ACCESS, CTP_KEEP_ALIVE, VIDEO_CTRL GET, OPEN_RT_STREAM e CLOSE_RT_STREAM) e receptor TCP de vídeo ligados à mesma rede Wi-Fi local pelo Android Network SocketFactory. Endereço fixado ao observado, comparação de sub-rede, sem exigência de internet, DNS externo, busca de portas ou fallback celular. Mensagens de erro por etapa. A porta de vídeo permanece somente leitura.
- Parser JPEG de registros observados no PCAP, limites de memória e dimensões, rejeição de formato diferente, tratamento de truncamento e limpeza de imagem antiga. Uma vaga de quadro pendente separa recepção de decodificação; quadros descartados localmente não são perda de pacotes do rádio.
- Perfil de reprodução PCAP local explicitamente rotulado. Não captura nenhuma conexão de outros aplicativos.
- OpenGL ES: upload do JPEG decodificado, FBO 1920×1080 para a fonte 1280×720, interpolação bilinear e filtro de nitidez adaptativa de cinco amostras, segunda passagem para encaixar na tela. Mantém proporção. Só amplia fontes inferiores ao alvo; bypass automático em sobrecarga térmica severa. Não é algoritmo AMD FSR, não cria novos detalhes físicos nem FPS.
- IA EfficientDet-Lite0 com LiteRT 1.2.0 e 2 threads CPU; modelo embarcado, classe COCO e escore ≥0,50, análise de pouca luz, texto assistivo em vez de caixas atrasadas. Uma análise em andamento; intervalo mínimo 550 ms adaptado ao custo. Sem IA generativa, navegação, comando físico, telemetria ou falsas informações.
- Sem anúncios, cadastro, assinatura, telemetria externa ou prazo. A permissão INTERNET é exigida para a conexão TCP local. A imagem é recebida por TCP não criptografado; não há upload ou serviços remotos. Gravação e fotografia locais são acionadas manualmente. Os controles ficam restritos à câmera no telefone. A rede física é selecionada manualmente pelo operador.

## Fotos e vídeos — 0.6.2

- Com vídeo recente, pressione **Foto**. O JPEG original da câmera, sem recompressão e sem padding de transporte, será publicado na galeria em `Pictures/RX Drone AI`.
- Pressione **Gravar** para iniciar a gravação da imagem da câmera. O botão muda de cor, indica preparação e depois o tempo de gravação; pressione novamente para parar e finalizar.
- O vídeo MP4 (AVC/H.264 por padrão; HEVC opcional desde 0.6.3, sem áudio) usa a resolução nativa dos quadros, com tempos de chegada reais. Não registra botões, textos, HUD, áudio do telefone, nem o filtro FHD da visualização. O gravador independente usa MediaCodec e superfície EGL; não usa a GPU/codec do telefone até o usuário iniciar a gravação.
- Vídeos concluídos ficam em `Movies/RX Drone AI`; as fotos e os vídeos aparecem no álbum RX Drone AI. Capturas de PCAP local recebem prefixo RX_REPLAY.
- Sessão interrompida, saída normal do aplicativo, alteração de resolução ou temperatura severa solicitam a finalização automática. Um encerramento abrupto do processo ou uma falha no encoder/armazenamento não garante recuperação. Uma gravação com menos de dois quadros é rejeitada.
- Android 10+: publicação via MediaStore com IS_PENDING até a conclusão, sem permissão ampla de arquivos. Android 8–9: permissão WRITE_EXTERNAL_STORAGE apenas para essa versão; arquivo temporário oculto e indexação ao final.
- Na gravação, a fila mantém no máximo um quadro pendente; se o encoder estiver ocupado, quadros podem ser descartados para preservar a recepção. O FPS do arquivo pode ser inferior ao recebido. O salvamento de fotos é independente.

## Opções avançadas e tela cheia — 0.6.3

- **Tela cheia**: oculta os painéis de controle, preserva o quadro inteiro no modo Ajustar e mantém saída acessível. O modo Preencher recorta o centro para ocupar toda a área útil, sem deformar a imagem. Os indicadores de replay e gravação, alerta térmico e perda de vídeo continuam disponíveis. Saia pelo botão Sair tela cheia ou Voltar.
- **Vídeo**: abre ajustes sem iniciar outra Activity nem alterar a sessão de câmera. Original (sem FBO), Full HD bilinear ou Full HD adaptativo (força de nitidez 0–70%). Brilho digital −20 a +20%, contraste 70–130%, saturação 0–150%. A cor é processada apenas na visualização; não altera os JPEGs ou MP4 originais.
- As preferências são salvas no dispositivo após Aplicar. Cancelar descarta alterações. Restaurar padrão volta ao modo adaptativo com nitidez 34%, cor neutra, enquadramento Ajustar e gravação AVC equilibrada. O botão rápido FHD alterna original/adaptativo.
- **Gravação MP4**: H.264 por padrão, H.265 somente quando o Android 10+ detecta um encoder por hardware com suporte ao formato de gravação selecionado. HEVC é revalidado ao iniciar gravação. A disponibilidade reportada pelo dispositivo não substitui o teste real do encoder.
- Qualidade de gravação Econômico, Equilibrado ou Alta (taxas alvo aproximadas 1,84 / 3,69 / 6,45 Mb/s na fonte 1280×720; o encoder decide a taxa efetiva). Para outras dimensões, o alvo é calculado e limitado. Os ajustes valem para a próxima gravação; não mudam um arquivo em andamento. Sem alteração da resolução, bitrate físico ou codec da transmissão da câmera.
- O protocolo CTP e os módulos de captura/IA permanecem iguais à versão anterior. A GPU desativa upscaling e cor adicionais ao detectar temperatura severa. Se um shader opcional ou FBO falhar, tenta preservar a visualização original.
- Os menus, tela cheia e encoders Android ainda necessitam teste no celular. Os shaders de imagem foram exercitados em Mesa EGL, e os cálculos geométricos na JVM.

## Fluidez e central de operação — 0.6.4

- **Meta de FPS**: Controles → selecione 15 (padrão conhecido), 30 ou 60 (experimental) → Salvar meta. A alteração vale na próxima conexão. Não troca a taxa durante uma sessão ativa. O frame rate de entrada é solicitado no parâmetro CTP OPEN_RT_STREAM, com a mesma dimensão 1280×720 e formato JPEG. O perfil de 15 FPS foi confirmado pelo PCAP original; o firmware pode aceitar uma taxa menor ou rejeitar o pedido. Em caso de recusa/falha do canal experimental, tenta uma vez o perfil 15 FPS; não insiste após erro de acesso. A taxa efetiva é a de chegada de quadros, não a meta negociada.
- O HUD e Controles exibem FPS recebidos, decodificados e efetivamente desenhados; não contam redesenhos ou quadros artificiais como novos frames. A taxa em Mb/s contabiliza bytes JPEG, sem overhead TCP/IP. O tempo local recepção→draw mede a etapa após o recebimento, não a latência ponta a ponta. A leitura de contadores se atualiza aproximadamente a cada segundo.
- Reutilização de bitmaps ARGB_8888 mutáveis de mesma dimensão com inBitmap; cache de até três bitmaps livres. Cada quadro tem referências explícitas para decodificação, prévia, gravação e IA, e só retorna ao cache após o último consumidor. Um quadro pendente limita a fila. Quadros locais vencidos são descartados em vez de acumular atraso.
- Quando o telefone fica atrás da fonte por duas janelas, reduz filtros opcionais e IA e usa FHD bilinear quando o upscaling estiver ativo; retorna após quatro janelas saudáveis. Temperatura severa ainda desliga o processamento adicional. A prévia não cria frames de movimento sintéticos.
- Ajuste de redução de ruído espacial no painel Vídeo (0–50%, padrão 12%) em regiões pouco contrastadas, sem filtro temporal; desativado se o modo fluidez estiver ativo ou temperatura severa. A aparência do vídeo original não muda na gravação e foto.
- O encoder MP4 usa uma taxa nominal adequada à taxa negociada, com timestamps reais, alvo de bitrate ajustado e limitado a 12 Mb/s. Não se promete 30/60 FPS no arquivo ou na tela caso a câmera não os forneça.
- **Controles**: central separada de operação; pausar/retomar prévia, ligar/desligar IA, conexão, Wi-Fi, PCAP e Ponto de pouso. A pausa não é um comando de voo; ela oculta a imagem, mantém o canal e pode manter gravação ativa. Se não houver gravação ativa, a decodificação fica suspensa durante a pausa.
- **Referência de pouso**: GPS do celular, com permissão de localização precisa solicitada ao usar o recurso; confirme o ponto fisicamente no local, com coordenadas, precisão estimada e hora. Salvo em preferências privadas locais; pode ser apagado. Não é o GPS do drone, não programa retorno, rota ou pouso e não envia coordenadas à aeronave. O controle físico continua necessário. Se a primeira permissão causar pausa do app, reconecte a câmera.
- Não foi implementado controle físico pelo aplicativo, pois não existe interface documentada e validada do modelo neste projeto. Nenhum comando de voo, alteração de limites ou automação foi acrescentado.

## Compilar

Android Studio: abra o diretório, use JDK 17, SDK 35, AGP 8.7.3, Gradle 8.9. As duas dependências AAR já estão em tools/. `./gradlew assembleDebug` é a rota padrão do Gradle; o build de depuração 0.9.0 também passou por essa tarefa. O APK assinado distribuído foi gerado diretamente com SDK, AAPT2, D8, zipalign e apksigner.

Linux: instale JDK 17+, Android SDK Platform 35 e build-tools 35.0.0. Defina ANDROID_HOME e execute `bash build-local.sh`. O script gera APK e cria sua chave de desenvolvimento própria se necessário. A chave privada usada para assinar o APK entregue NÃO está no ZIP. Uma compilação por outra chave não atualiza o APK anterior; a assinatura técnica é diferente e não representa publicação oficial.

## Repetir testes offline

- `python tests/extract_video.py /caminho/captura.pcap /caminho/novo/video.bin`
- `bash tests/run-parser.sh /caminho/captura.pcap /caminho/video.bin`
- `bash tests/run-camera.sh /caminho/video.bin` — câmera TCP simulada com quadro real do PCAP, verifica sequência de inicialização, manutenção e encerramento da sessão, e recusa explícita.
- `bash tests/run-media.sh /caminho/video.bin` — testa JPEGs reais e timestamps da gravação.
- `bash tests/run-options.sh` — limites de ajustes, dimensionamento e recorte proporcional.
- `bash tests/run-performance.sh` — teste de 10 mil quadros com referências concorrentes e algoritmo de fluidez.
- `bash tests/run-rate.sh /caminho/video.bin` — fluxo local de JPEGs reais a 30/60 FPS, sem testar hardware de câmera.
- Para teste GPU/IA, instalar Python com PyOpenGL, ai-edge-litert, NumPy e Pillow, além de Mesa EGL, depois executar `python tests/gpu_and_ai.py /caminho/video.bin`.
- Os ensaios requerem o PCAP do usuário; ele e os JPEGs extraídos NÃO estão no projeto.

Os resultados históricos estão em `docs/validacao.md`. Para a versão 0.9.0, consulte [os ensaios de renderização e diagnóstico](docs/l900-render-diagnostics.md).

## Licenças e fontes

O código próprio do receptor e shader foi criado para o projeto a partir do fluxo de vídeo fornecido. Não inclui trechos do XAPK original. O formato observado é documentado aqui apenas para a revisão examinada, sem declaração de API oficial. O modelo EfficientDet-Lite0 (Google TensorFlow, ficha Apache 2.0) e LiteRT 1.2.0 (Apache 2.0) incluem licença em assets/LiteRT-LICENSE.txt e nos AARs. Rótulos COCO do modelo foram extraídos de seus metadados. Gradle Wrapper 8.9: Apache 2.0.

- https://www.kaggle.com/models/tensorflow/efficientdet/tfLite/lite0-detection-metadata/1
- https://storage.googleapis.com/download.tensorflow.org/models/tflite/task_library/object_detection/android/lite-model_efficientdet_lite0_detection_metadata_1.tflite
- https://github.com/google-ai-edge/LiteRT
- https://developer.android.com/reference/android/net/Network
- https://developer.android.com/reference/android/opengl/GLES20

## Referências do protocolo de câmera

A interface CTP de câmera está descrita publicamente nos exemplos Wi-Fi camera da JieLi; IP, portas, parâmetros e ordem foram confirmados na captura fornecida, não por teste físico desta versão.

- https://doc.zh-jieli.com/AC79/zh-cn/release_v1.0.3/project_template/wifi_camera/index.html
- https://github.com/OpenIPC/decoder/blob/v2/docs/toys.md

- https://developer.android.com/reference/android/graphics/BitmapFactory.Options
- https://github.com/OpenIPC/decoder/blob/v2/docs/toys.md (documentação pública do parâmetro fps do CTP; não comprova suporte desta aeronave)
