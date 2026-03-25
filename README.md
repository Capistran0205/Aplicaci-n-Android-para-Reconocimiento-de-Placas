# 🔍 Reconocimiento de Placas Vehiculares

Aplicación Android que detecta y lee automáticamente el texto de placas vehiculares usando la cámara del dispositivo. Combina detección de objetos con YOLO TFLite y reconocimiento óptico de caracteres (OCR) con Google ML Kit.

---

## 📱 Demo

| Estado idle | Detección exitosa | Sin resultado |
|:-----------:|:-----------------:|:-------------:|
| Cámara lista para capturar | Placa detectada con bounding box | OCR no encontró formato válido |

---

## ✨ Características

- 📷 **Captura de imagen** con CameraX optimizada para baja latencia
- 🤖 **Detección YOLO on-device** — sin conexión a internet, completamente local
- 🔤 **OCR con ML Kit** sobre la región recortada de la placa
- 🧠 **Corrección automática** de errores comunes OCR (0↔O, 1↔I, 5↔S, 8↔B)
- ✅ **Validación de formato** para placas mexicanas (XXX-000-X y X-000-XXX)
- 🟩 **Bounding box animado** dibujado sobre la posición exacta de la placa
- 🎨 **UI moderna** con Jetpack Compose y tema oscuro

---

## 🛠️ Tecnologías

| Tecnología | Versión | Uso |
|---|---|---|
| Kotlin | 2.x | Lenguaje principal |
| Jetpack Compose | BOM 2024 | Interfaz de usuario |
| CameraX | 1.3.1 | Captura de imágenes |
| TensorFlow Lite | 2.14.0 | Inferencia YOLO on-device |
| Google ML Kit OCR | 19.0.0 | Reconocimiento de texto |
| Kotlin Coroutines | 1.7.3 | Operaciones asíncronas |
| ViewModel + StateFlow | 2.7.0 | Arquitectura MVVM |

---

## 🏗️ Arquitectura

El proyecto sigue el patrón **MVVM** con separación clara de responsabilidades:

```
┌─────────────────────────────────────────┐
│              VIEW (Compose)             │
│  PlacasScreen · BoundingBoxOverlay      │
│  ResultCard · CameraPreview             │
└──────────────┬──────────────────────────┘
               │ StateFlow
┌──────────────▼──────────────────────────┐
│            VIEWMODEL                    │
│  PlacasViewModel · DetectionState       │
└──────┬───────────────────┬──────────────┘
       │                   │
┌──────▼──────┐    ┌───────▼──────────────┐
│    MODEL    │    │        LOGIC         │
│ BoundingBox │    │ YoloDetector         │
│ PlateResult │    │ PlateValidator       │
└─────────────┘    └──────────────────────┘
```

### Pipeline de detección

```
📸 Captura
    │
    ▼
🤖 YOLO TFLite     → detecta ubicación de la placa → BoundingBox
    │
    ▼
✂️  Recorte         → extrae la región de la placa del bitmap original
    │
    ▼
🔤 ML Kit OCR      → lee el texto dentro del recorte → ["ABC123D", ...]
    │
    ▼
✅ PlateValidator   → corrige errores y valida formato → "ABC-123-D"
```

---

## 📁 Estructura del Proyecto

```
app/src/main/
├── assets/
│   └── license_plate_best.tflite      ← modelo YOLO (ver configuración)
└── java/com/app/reconocimientodeplacas/
    ├── MainActivity.kt                 ← entrada, permisos de cámara
    ├── models/
    │   ├── BoundingBox.kt              ← coordenadas de detección YOLO
    │   └── Models.kt                   ← PlateResult (texto + confianza)
    ├── viewmodel/
    │   └── PlacasViewModel.kt          ← pipeline + DetectionState
    ├── ui/theme/
    │   ├── PlacasScreen.kt             ← UI principal con Compose
    │   ├── Color.kt
    │   ├── Theme.kt
    │   └── Type.kt
    ├── yolo/
    │   └── YoloDetector.kt             ← inferencia TFLite [1,5,2100]
    └── utils/
        └── PlateValidator.kt           ← validación y corrección OCR
```

---

## ⚙️ Configuración

### Requisitos

- Android Studio Hedgehog o superior
- Android SDK 32+ (minSdk = 32)
- Dispositivo o emulador con cámara

### 1. Clonar el repositorio

```bash
git clone https://github.com/tu-usuario/reconocimiento-de-placas.git
cd reconocimiento-de-placas
```

### 2. Agregar el modelo TFLite

El modelo no se incluye en el repositorio por su tamaño. Tienes dos opciones:

**Opción A — Usar tu propio modelo entrenado:**
```bash
# Exportar desde Ultralytics
yolo export model=best.pt format=tflite imgsz=320
```
Copiar el archivo `best_float32.tflite` generado a:
```
app/src/main/assets/license_plate_best.tflite
```

**Opción B — Cambiar el nombre del modelo:**
Si tu modelo tiene un nombre diferente, actualizar la constante en `YoloDetector.kt`:
```kotlin
private const val MODEL_FILE = "tu_modelo.tflite"
```

### 3. Compilar y ejecutar

Abrir el proyecto en Android Studio y presionar **Run ▶️**, o desde la terminal:

```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

---

## 📐 Formato de Placas Soportado

El validador reconoce los dos formatos de placas vehiculares mexicanas:

| Formato | Patrón | Ejemplo |
|---|---|---|
| Formato 1 | `XXX-000-X` | `ABC-123-D` |
| Formato 2 | `X-000-XXX` | `A-123-BCD` |

### Correcciones OCR automáticas

| Carácter leído | Corrección en posición de letra | Corrección en posición de número |
|:---:|:---:|:---:|
| `0` | → `O` | — |
| `1` | → `I` | — |
| `5` | → `S` | — |
| `8` | → `B` | — |
| `O` | — | → `0` |
| `I` | — | → `1` |
| `Z` | — | → `2` |
| `S` | — | → `5` |
| `B` | — | → `8` |

---

## 🔧 Configuración del Modelo YOLO

El detector usa los siguientes parámetros ajustables en `YoloDetector.kt`:

```kotlin
private const val INPUT_SIZE  = 320     // tamaño de entrada del modelo
private const val CONF_THRESH = 0.35f   // confianza mínima (0.0 - 1.0)
private const val IOU_THRESH  = 0.45f   // umbral NMS para eliminar duplicados
private const val MAX_RESULTS = 10      // máximo de detecciones antes de NMS
```

El modelo produce salida en formato `[1, 5, 2100]` donde los 5 valores por detección son `[cx, cy, w, h, confidence]` con coordenadas normalizadas entre 0 y 1.

---

## 📦 Dependencias principales

```kotlin
// CameraX
implementation("androidx.camera:camera-core:1.3.1")
implementation("androidx.camera:camera-camera2:1.3.1")
implementation("androidx.camera:camera-lifecycle:1.3.1")
implementation("androidx.camera:camera-view:1.3.1")

// TensorFlow Lite
implementation("org.tensorflow:tensorflow-lite:2.14.0")
implementation("org.tensorflow:tensorflow-lite-support:0.4.4")

// ML Kit OCR
implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.0")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
```

## 📄 Licencia

```
MIT License

Copyright (c) 2026

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
```

---

## 🤝 Contribuciones

Las contribuciones son bienvenidas. Para cambios importantes, abre primero un issue para discutir qué te gustaría cambiar.

1. Fork del repositorio
2. Crear rama: `git checkout -b feature/nueva-funcionalidad`
3. Commit: `git commit -m 'Agrega nueva funcionalidad'`
4. Push: `git push origin feature/nueva-funcionalidad`
5. Abrir Pull Request
