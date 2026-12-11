# RoadSense (Android)

Real-time road object detection on an Android phone with **YOLO11** and **YOLOv8**, plus driving-safety
and research tools. Kotlin, Jetpack Compose (Material 3), CameraX, ONNX Runtime Mobile, ML Kit (offline OCR).
Everything runs on the phone; no video is uploaded.

## Screens (side drawer navigation)
- **Drive** - full-bleed camera with floating glass widgets: speed, model/FPS/latency, safety strip (Bahasa Malaysia /
  English), scene chips, traffic density, time gap, counting-line totals, voice / language / dim toggles, and one control
  dock (pause, SNAP, flip). Detections are drawn as corner brackets with in-box labels, class colour and distance.
- **Plates** - Malaysian plate scan from the live camera, search by plate / prefix / state, "Needs review" filter,
  fix or remove, plate shown like a real plate with a confidence bar.
- **Model duel** - YOLO11 and YOLOv8 on the *same* live frame: solid lime vs dashed violet boxes, latency, objects per
  frame, confidence, **agreement %**, per-frame disagreements, CSV export.
- **Journey** - drive score from logged safety events, trip stats, counting-line totals (A->B / B->A per class),
  event log with GPS + CSV export, recorded-video analysis.
- **Snapshots** - photo grid of saved SNAPs; each opens a detail page (detections / original tabs, metrics strip, class bars).
- **Settings** - model, thresholds, counting line, NNAPI, spoken alerts + language, theme, dim.

## What is new compared with a plain detector app
- **Safety engine**: following-distance (time gap = distance / your GPS speed), time-to-collision from the change in
  estimated distance, pedestrian-in-lane warning and hard-braking detection, with **spoken alerts** (BM or English).
- **Model Duel** for research comparison on identical frames.
- **Drive score + event log** with GPS, exportable.
- **Counting line** with direction and class, and a traffic-density meter.

## Honest limitations
- Distance is a rough estimate from box height (assumes ~66 degree camera FOV and typical object heights). Time gap and
  time-to-collision need GPS speed (outdoors, with permission). This is a coaching / research aid, **not** a certified
  collision-warning system. Mount the phone securely and do not rely on it.
- Duel agreement shows how often models agree, not which is correct. Precision / recall / mAP need ground-truth labels.
- Plate reading is ML Kit OCR on the vehicle crop (no dedicated plate detector); the confidence is a heuristic from
  repeated agreeing reads. Always verify plates.
- Speed comes from GPS; the street name needs internet. Spoken Malay needs a Malay voice installed (else English).
- Plates, events and GPS stay on the phone; use "Delete all" (ANPR) and "Clear log" (Trip) to wipe them.
- Only COCO road classes unless you add a custom model (below). NNAPI may be slower or less accurate on some phones.

## Get the APK without Android Studio
1. Push this project to a GitHub repository (include the hidden `.github` folder).
2. **Actions** -> **Build APK** (runs on every push, or *Run workflow*). It exports YOLO11n and YOLOv8n to ONNX and
   builds the app (about 10-15 minutes).
3. Open the finished run -> **Artifacts** -> download `AIRoadDetector-debug-apk`, unzip, install `app-debug.apk`.

## Build locally
```bash
pip install -U ultralytics onnx onnxslim
python scripts/export_models.py n      # yolo11n.onnx + yolov8n.onnx into app/src/main/assets
gradle assembleDebug                   # Gradle 8.9, JDK 17
```

## Custom road classes (potholes, ambulances ...)
Train in Colab, export with `imgsz=640, opset=12`, copy the `.onnx` into `app/src/main/assets/` and add
`<same name>.txt` listing class names (one per line, in class order).
