# RepairFlow AI — Day 1 integration

Merge the patch into the existing project root (the folder containing `gradlew.bat`). Preserve `app/google-services.json` and `local.properties`. Existing Gradle configuration, welcome/splash/login layouts and artwork remain intact. No new dependencies. Do not copy files into a second nested `app` folder. The patch is source only, not an APK.

## Deploy rules and build
1. Firebase Console → Firestore → Rules. Replace all rules with the contents of `firestore.rules` from the project root and Publish. Keep the free Spark plan. Do not enable test mode.
2. Android Studio terminal: `./gradlew.bat assembleDebug` (PowerShell: `.\gradlew.bat assembleDebug`). Run on your phone. Use the same Firebase project you already registered.
3. Create four accounts with real accessible email addresses and distinct strong passwords using the app's signup screen. Do not publish these passwords. Public signup creates customer profiles only.
4. Bootstrap privileged accounts in the trusted Firebase Console (not the Android app): Authentication → Users, copy the UID of each intended staff account. Firestore → Data → users → matching UID → edit the existing `role` string to `owner`, `reception` or `technician` respectively. Leave the fourth as `customer`. Do not modify `uid`, `email` or `createdAt`. Sign out/in after a role change. This console-only provisioning is intentional. The owner dashboard has a read-only staff directory. For revocation, the console administrator can set `active` (Boolean) to false and disable the account in Authentication if appropriate.
5. Sign in as owner. Customer records → Add customer → select registered customer. Device intake → Add device → select customer. Repair tickets → New repair ticket → select device. Open ticket → Assign technician, record diagnosis / send estimate. Customer signs in → Track my repairs → approve estimate. Technician signs in → Assigned repairs → update status from approved to in repair, quality testing, ready for pickup. Owner/reception marks delivered. Owner adds inventory part, edits quantity, verifies low-stock label. Sign out between role tests.
6. Verify customer cannot access others' tickets or staff functions, technician sees assigned tickets only, no account can self-promote. Test rejected inputs, password reset email, relaunch session, light/dark and network loss. Rules still need emulator or live positive/negative permission tests. No claim of completed testing.

## Data model used by this patch
Single-shop collections: `users/{authUid}`, `customers/{customerUid}`, `devices/{autoId}`, `repairTickets/{autoId}`, `inventoryParts/{autoId}`. Customer and device removal is archive/restore to protect ticket history. Owners can permanently delete cancelled tickets and inventory parts. Ticket documents contain customer-visible diagnosis and estimate; do not store internal or sensitive notes in these fields. Ticket updates use optimistic transactions. Monetary values are integer paisa. User profiles use `name` as in the starter rules, not the previous unused `User.fullName` POJO. The other earlier POJOs are retained but these screens use explicit Firestore maps. The application uses role-specific navigation inside one native workspace Activity; public signup cannot assign a staff role. Network access is required to verify roles and to display confirmed records. This version does not offer fully offline workflows.

## Remaining (Day 2 / Day 3)
Custom original dataset, TensorFlow training, evaluation, TFLite model and personalized inference; separate audit trail, transactional part usage/reservations, versioned estimates, pickup QR, invoice PDF, warranty, notifications, photo evidence, advanced analytics, WorkManager/receivers, complete 16 KB and device/security testing, final documentation/viva. Basic inventory and current ticket status are implemented; not full business modules. No AI training has been performed. No APK or Android build was produced in the patch environment.

## Local Git checkpoint only
The uploaded archive accidentally included another tracked `RepairFlowAI-current.zip`. Remove it from Git and ignore it so it is not pushed. Back up the file elsewhere first if you need it.

```powershell
git rm --cached --ignore-unmatch RepairFlowAI-current.zip
git add .gitignore app/src/main firestore.rules DAY1_SETUP.md
git diff --cached --name-only
git commit -m "Integrate Firebase authentication and role-based repair workflows"
git status
```

Do not push until Sunday as planned. Keep credentials and private customer data out of Git. Only use fictitious customer data for tests.
