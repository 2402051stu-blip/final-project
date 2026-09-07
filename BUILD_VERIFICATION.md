SmartQueue combined update

Included updates:
- Purple SmartQueue UI/theme and branded splash/icon assets
- Universal Customer / Staff / Admin navigation
- Admin staff invitation + section assignment system (Spark-plan approach; no Cloud Functions)
- Staff registration/login routing by queueId
- Universal navigation drawer + profile screen
- Functional Settings and Help & Support screens
- Restaurant flow preserved as the master implementation
- Dental Clinic customer queue and staff queue
- Universal My Queue support for active Restaurant/Dental tickets
- Firestore rules file included
- Play Store release checklist included

Verification:
- Static source/resource sanity checks passed.
- Full Android Gradle build could not be executed in this environment because the Gradle wrapper attempted to download Gradle from services.gradle.org and outbound network access is unavailable.
