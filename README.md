# PourCount Android — Beta candidate 1.0

A Kotlin + Jetpack Compose Android prototype for pub/bar liquor stock tracking.

## Included in this beta candidate
- Dark charcoal and gold interface.
- Dashboard with bottle count, estimated shots and low-stock count.
- Add bottles with brand, liquor type, bottle size, empty bottle tare weight and calibrated shot weight.
- Manual bottle weighing in grams or kilograms (normalised to grams).
- Remaining liquor weight and estimated/full-shot calculations.
- Individual bottle list and grouped totals by brand, liquor type and bottle size.
- Local persistence: registered bottles and their latest measurements remain saved on the same phone after closing/reopening the app.
- GitHub Actions workflow to compile a debug APK in the cloud, without installing Android Studio locally.

## Important beta limitations
- This candidate stores data locally on each phone. It does **not** yet sync between phones or provide the shared business login.
- Cloud sync requires a Firebase project, Android app registration for package `com.pourcount.app`, Authentication and Firestore configuration, plus secure Firestore rules. Do not use public/open database rules.
- Daily/monthly reports, detailed audit history, receiving/sales transactions, stock value and multi-user cloud sync are not implemented yet.
- It is a beta candidate for controlled testing, not a production stock/accounting system. Verify measurements against a known test bottle before relying on results.

## Build an APK without installing Android Studio
1. Create a GitHub account if you do not already have one.
2. Create a new repository named `PourCountAndroid`.
3. Upload the **contents** of this project folder to the repository (including the `.github/workflows/build-apk.yml` file). Ensure the default branch is `main`.
4. Open the repository's **Actions** tab. Enable Actions if GitHub asks.
5. Select **Build PourCount APK** and choose **Run workflow** (or push a commit to `main` to trigger it).
6. When the workflow finishes successfully, open that run and download the `PourCount-Beta-APK` artifact.
7. Extract the downloaded artifact ZIP. The file inside is `app-debug.apk`.
8. Send the APK to Android phones and install it. Android may ask the user to allow installation from that source.

This is a debug APK for beta testing. A release APK for wider distribution should be signed with a securely stored release key before public distribution.

## Calculation
`liquorWeightG = currentBottleWeightG - emptyBottleWeightG`

`estimatedShots = liquorWeightG / calibratedShotWeightG`

The calibrated shot weight must be measured for the actual spirit and pour size. Nominal 25 ml pours have different weights depending on liquor density. For consistent tare measurements, weigh the empty bottle with the same cap/accessories that will be present during normal weighing.
