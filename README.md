# PourCount Android

PourCount is a Kotlin + Jetpack Compose liquor-weighing calculator. Liquor profiles (name, full bottle weight, empty bottle weight, and shot weight) are synchronized through Cloud Firestore so devices using the app share the same profiles. Local preferences provide startup/offline fallback.

## Firebase setup

1. `app/google-services.json` contains the Android Firebase configuration supplied for project `pourcount-77d06`. Use the real Firebase Android app configuration, not a mock configuration.
2. In Firebase Console, enable **Authentication → Sign-in method → Anonymous**.
3. Create a **Cloud Firestore** database in the same project.
4. Publish the included `firestore.rules` using the Firebase CLI (`firebase deploy --only firestore:rules`) or paste its contents into the Firestore Rules tab.
5. Build and install the app on each device. Anonymous-authenticated devices read and write the shared `liquorProfiles` collection in real time. Profiles already saved locally are copied to Firestore the first time an empty cloud collection is observed.

The rules allow any authenticated app user, including anonymous users, to read/write the shared profile collection. This is suitable only when the shared data is not sensitive and anyone using the app may modify it. For private groups, add a real sign-in flow and restrict rules to authorized users. Never publish Firestore with unrestricted public read/write rules.

## Features
- Live case-insensitive search and shared profile updates.
- Add, edit, and delete profiles across devices.
- Full bottle, empty bottle, and shot weights stored internally in grams.
- Grams/kilograms input; decimal points and commas accepted.
- Remaining shots and percentage calculator with weight validation.
- Firestore offline caching and local saved-profile fallback.

## Build an APK
The GitHub Actions workflow builds a debug APK. Run it from the repository's Actions tab and download the generated artifact. The APK is for testing; distribute a signed release build.

## Calculation
- `liquorWeightG = currentBottleWeightG - emptyBottleWeightG`
- `remainingShots = liquorWeightG / shotWeightG`
- `remainingPercent = liquorWeightG / (fullBottleWeightG - emptyBottleWeightG) * 100`
