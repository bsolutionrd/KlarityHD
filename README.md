# KlarityHD

Estados de WhatsApp nítidos, sin borrosidad.

KlarityHD prepara tus fotos y videos antes de subirlos a tu estado, para que
WhatsApp los comprima lo menos posible y se vean en HD de verdad.

## Cómo funciona

1. Eliges una foto o un video.
2. KlarityHD lo optimiza: tamaño exacto de estado (1080×1920), enfoque y
   calidad cuidada.
3. Lo compartes en tu estado de WhatsApp.

## Funciones

- Fotos: redimensiona a 1080×1920 (o Full HD+ 1440×2560), rellena con fondo
  desenfocado si la foto no es vertical, aplica enfoque y guarda en galería.
- Videos: transcodifica a 1080×1920 en H.264 con Media3 Transformer.
- Antes / después con barra deslizante.
- Historial de optimizados y ajustes (calidad automática, guardar copia, tema).
- Comparte directo a WhatsApp o WhatsApp Business.

> Ninguna app puede publicar directo en el estado ni saltarse la compresión de
> WhatsApp. KlarityHD prepara el archivo para que comprima menos.

## Descargar

Descarga el APK desde la pestaña **Releases** de este repositorio.

## iPhone (IPA)

La misma app para iOS está en `ios/` (SwiftUI, iOS 16+): mismo diseño, foto
1080×1920 con fondo desenfocado y enfoque, video 1080×1920, historial,
ajustes y compartir a WhatsApp. El IPA se compila sin firmar con GitHub
Actions (`.github/workflows/ios.yml`) y se instala con AltStore, Sideloadly o
similar.

## Compilar

El APK se compila con GitHub Actions (`.github/workflows/build.yml`) en cada
push a `main` y se publica como Release al crear una etiqueta `v*`. El IPA se
publica con una etiqueta `ios-v*`.

Hecha por Perez Systems.
