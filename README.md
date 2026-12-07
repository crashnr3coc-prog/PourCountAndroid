# PourCount Android

PourCount is an offline Kotlin + Jetpack Compose liquor-weighing calculator. Save measurements for each liquor/bottle profile, enter the current bottle weight, and immediately see remaining liquor, fractional shots, and bottle percentage. Saved profiles are stored locally on the device.

## Calculator features
- Live, case-insensitive search of saved liquor types.
- Add, edit, and delete measurement profiles, with duplicate-name prevention.
- Full bottle, empty bottle, and standard-shot weights stored internally in grams.
- Grams and kilograms supported; decimal points and commas accepted.
- Double-precision remaining weight, remaining shots (displayed to two decimals), and remaining percentage.
- Validation prevents calculations below the empty bottle weight or above the full bottle weight.
- Dark charcoal and gold interface; no accounts or network access required.

PourCount is a weighing calculator only. It does not track bottle quantities, stock movements, sales, employees, suppliers, or inventory reports.

## Build an APK
The GitHub Actions workflow builds a debug APK. Run the workflow from the repository's **Actions** tab, then download the generated artifact. The APK is suitable for testing; distribute a signed release build for production installs.

## Calculation
- `liquorWeightG = currentBottleWeightG - emptyBottleWeightG`
- `remainingShots = liquorWeightG / shotWeightG`
- `remainingPercent = liquorWeightG / (fullBottleWeightG - emptyBottleWeightG) * 100`

All stored and calculated weights use grams and Kotlin `Double` precision.
