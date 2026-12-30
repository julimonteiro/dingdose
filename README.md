# DingDose

Alarme chato para as doses das 09h30 e 21h30.

    ./gradlew --offline :app:testReleaseUnitTest :app:assembleRelease
    adb install -r app/build/outputs/apk/release/app-release.apk

- Toca 60 s (volume de alarme no máximo + vibração), repete a cada 3 min nos primeiros 15 min
  e depois a cada 2 min, até você segurar o botão por 2 s.
- Desliga o Não Perturbe enquanto toca (precisa do acesso concedido no app) e religa depois.
- Em ligação, só vibra.
- "Forçar parada" nas configurações do Android cancela os alarmes até o app ser aberto de novo.
- Horários em `Schedule.TIMES`. O APK é assinado com a chave de debug deste Mac.
- O app guarda o histórico de cada dose (tomada, com o horário, ou não confirmada) e mostra as últimas 28.
- Segue o idioma do celular: inglês por padrão, português em celulares em português.
