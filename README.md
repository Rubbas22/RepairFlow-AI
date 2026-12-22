# RepairFlow AI

**Android repair shop management and personalized service assistant**

A customer can register a device, request a repair, review a quote and check whether the device is ready. Reception and technicians work from the same ticket. The owner can follow inventory movements and recorded parts costs.

**Rubbas Amjad · 242201096 · BS Computer Science, semester 5**  
Mobile Application Development Lab · Sir Uzair · KICSIT

## Completed implementation milestones

- [x] **01 · Project foundation** — Android Studio, Java 11, native XML, SDK 26–37 and Git version control.
- [x] **02 · Interface** — Glacier Titanium styling, splash, login, forms, dialogs and navigation.
- [x] **03 · Authentication** — Firebase email registration, sign-in, password reset and saved-account switching.
- [x] **04 · Data access** — Firestore data model and [role-based rules](firestore.rules).
- [x] **05 · Intake** — customer profiles, device registration, repair requests and technician assignment.
- [x] **06 · Workshop** — inspection checklist, photo evidence, diagnosis, status history, estimates and customer decisions.
- [x] **07 · Inventory** — part records, stock adjustments, repair issues, low-stock indicators and RecyclerView movement history.
- [x] **08 · Handover** — private pickup code, QR scanning, [optional laptop viewer](PickupDesk/README.txt), payments, PDF receipts and warranty claims.
- [x] **09 · Training data** — grouped English and Roman Urdu practice examples with source labels.
- [x] **10 · Model training** — 20-intent classifier trained from scratch, validation, testing, confusion matrix and TFLite export.
- [x] **11 · Android integration** — local classification, confidence rejection and authorized ticket lookups.
- [x] **12 · Conversation support** — separate Java replies for greetings, app introductions and farewells.
- [x] **13 · Verification tools** — stock checks, conversation tests, an Android model smoke test and an APK alignment checker.
- [x] **14 · Documentation and packaging** — reproducible training instructions, build checks and a Windows submission script.

## Four account roles

| Role | Main actions |
| --- | --- |
| Customer | Register a device, submit a request, review a quote, track repairs and show a private pickup pass. |
| Reception | Confirm intake, assign a technician, send a quote, verify pickup and record payment. |
| Technician | Inspect assigned devices, record diagnosis, issue parts on approved repairs and complete quality testing. |
| Owner | Manage the parts catalogue, review shop activity and inspect payment less recorded parts cost. |

A declined quote returns the ticket to inspection. Staff can revise it. An approved repair can move through repair and quality testing to pickup. Delivery requires a matching pass. A delivered ticket offers receipt and warranty actions. The recorded parts margin excludes labour and overhead.

## How the assistant works

[Training notebook and data](ai-training/v3-practice/) · [Evaluation scores](ai-training/v3-practice/reports/results.json) · [Confusion matrix](ai-training/v3-practice/reports/confusion.png) · [Android model](app/src/main/assets/repairflow_ai/)

The V3 training run used 10,000 AI-assisted practice messages plus 236 short training phrases. It trained a linear SGD classifier from scratch. The included practice data does not establish compliance with a fully student-authored dataset requirement. The notebook has a separate student mode. The app uses no hosted generative model.

| Recorded practice result | Value |
| --- | ---: |
| Overall accuracy | 1,111 / 1,520 · 73.09% |
| Accepted answers | 945 / 1,520 · 62.17% |
| Correct among accepted | 833 / 945 · 88.15% |
| Macro F1 | 0.7415 |

The same benchmark was inspected during development. Real-world results may differ. A score estimates the question category. Firestore supplies live status under the signed-in role. The assistant cannot approve a quote or mark a repair delivered.

## Build and verify on Windows

1. Open the repository root in Android Studio. Install Android SDK 37 and use the Android Studio JBR. The Java language target is 11.
2. Register `com.rubbas.repairflow` in your Firebase project. Place the matching Android configuration at `app/google-services.json` locally. Enable email/password authentication and create Cloud Firestore.
3. Review the [rules](firestore.rules) and publish them to the intended Firebase project. Git commits do not deploy Firebase rules. New accounts start as customers. An authorized administrator assigns `owner`, `reception` or `technician` to the matching `users/{uid}.role` for test staff.
4. Install Python 3.12 for the static native-library checks. From the project root run the following in PowerShell.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Verify-Windows.ps1
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. For an emulator or a USB-connected test device use `.\gradlew.bat connectedDebugAndroidTest`. The static 16 KB alignment check does not replace a launch on a 16 KB device.

## Demonstration and submission

Use fictional test records. Ask “Meri repair ka status kia ha?” and compare the result with the customer dashboard. Try a second customer, check that the first ticket is absent, and confirm that a wrong pickup code cannot complete delivery. Keep saved sessions on trusted devices only. Do not publish customer records, pickup passes, credentials or signing keys.

With the report saved in Downloads, run the following command to verify the build and assemble a local ZIP with the report, debug APK, tracked project source, training evidence and lint report.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Make-Submission.ps1
```

The source export excludes the local Firebase configuration. The ZIP is intended for private academic submission. The latest build, live Firebase permissions and device behaviour must be checked in the configured environment.
