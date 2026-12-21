# RepairFlow AI | Java + XML | Glacier Titanium
## Pehle app
1. Existing project mein update ke liye extracted folder mein PowerShell open karo. Run powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Apply-RepairFlow.ps1
2. Installer known V3 Guided, Smart Inventory aur Switch Diagnostics versions ko accept karta hai. Local changes par ruk jaye to files force overwrite na karo. Original .git, AI assets aur app/google-services.json preserve hote hain. Purane ai-training folder ko nahi cherta. Agar alag copy chahiye to included RepairFlowAI folder Android Studio mein open karo aur apne original project se app/google-services.json copy karo.
3. Original project terminal mein powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Verify-Windows.ps1 chalao. Android SDK 37, Gradle dependencies aur Android Studio JBR required. APK app/build/outputs/apk/debug/app-debug.apk mein milti hai. 16 KB Python check 64-bit binaries aur packaging inspect karta hai. 16 KB emulator par launch bhi test karo.
4. Firestore Database > Rules mein live rules ka backup lo. Agar rules different hain, custom changes preserve kar ke firestore.rules review aur publish karo. Client update khud rules deploy nahi karta. Sirf fictional data se pehle test karo. New registrations customer hoti hain. Owner, reception, technician test accounts ke users/{UID}.role ko admin console se set karo. Update staff phones together.
5. Same debug signing key wali APK installed version ke upar install karo. Saved users ke liye trusted personal device aur PIN use karo. Phone unlock kar sakne wale log saved accounts use kar sakte hain. Shared device par Sign out se saved account remove karo.

## Phone test
- Login > Switch / use saved account. Owner, technician, customer aur reception ke darmiyan switch karo. Device unlock cancel kar ke dobara try karo. Purana data kisi aur account mein nahi aana chahiye. Agar crash ho to reopen par diagnostic dialog ka screenshot lo. Native crashes aur OS process kills ka report guaranteed nahi.
- Owner > Inventory. New part cost 500, sale 700, opening quantity 5, reorder 2. Purane part ki purchase cost Edit part details mein set karo.
- Customer > Devices > request repair. Reception intake confirm kare aur technician assign kare. Technician inspection aur diagnosis record kare. Owner 2500 ka estimate bheje. Customer approve kare.
- Technician > Start repair > Use spare part > 3. Balance 2 aur low-stock alert verify karo. Dobara 3 issue reject hona chahiye. Har alag successful Save naya issue hai. Owner > Inventory > Movement history mein entry dekho.
- Quality testing > Ready for pickup. Customer QR doosre phone par scan karo ya manual pickup code use karo. Delivery ke baad payment aur PDF receipt check karo. Warranty request aur staff response test karo.
- Owner > ticket > Parts cost & gross profit. Cost 1500, received payment minus parts 1000. Labour, overhead aur purane unlogged parts included nahi. Cancel par automatic stock reversal nahi hota. Unused part manually receive karo. Inventory readers including technicians can access costs. Low-stock alerts in-app hain.
- Test denied cross-account access, offline retry, simultaneous final-unit issue, QR reuse and invalid codes before real deployment. Check git status and git diff before committing changes. Do not commit private files.

## Phir student AI
App mein purana draft model testing ke liye hai. Final submission ke liye apna dataset likho. student-training/intents.json ki tamam 20 categories cover karo. student-training/dataset/student_examples.csv UTF-8 mein columns text,intent,source hain. Har line mein apna unique English ya Roman Urdu sawal, exact label aur student likho. Commas wale sawal double quotes mein rakho. Customer data use na karo. Kam az kam 3 distinct groups per class split ke liye chahiye. Behtar evaluation ke liye 25-40 diverse examples per class se start karo. Purane AI drafts final dataset mein shamil nahi kiye.
Original project root se Windows PowerShell mein:
```
py -3.12 student-training/train_and_install.py --check-data
py -3.12 -m pip install -r student-training/requirements.txt
py -3.12 student-training/train_and_install.py
.\gradlew.bat assembleDebug
```
Script random weights se training karta hai. Reports, confusion matrix, dataset splits aur model hashes student-training mein milenge. Keras/TFLite agreement check ke baad chaar assets update hote hain. local-backups folder git mein mat bhejna. Submission se pehle held-out metrics, split leakage aur phone par live answers check karo. No Gemini or pretrained weights. Evaluation scores are not guaranteed.
