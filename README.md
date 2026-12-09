# MEISHI Android / ML Kit OCR prototype

## What this prototype does
- Android native app scaffold
- Select a business-card image from the phone
- Preview and rotate the image by 90 degrees
- Run Google ML Kit Japanese text recognition locally on the device
- Show the raw recognized text for quality testing

## Not included yet
- Automatic business-card field classification / editable contact form
- Outlook / Microsoft Graph sign-in and shared-folder writing
- Duplicate detection
- Camera capture UI (this first test uses the Android photo picker)

## Build
This project is prepared for a cloud build using GitHub Actions:
1. Create a private GitHub repository on the phone.
2. Upload these project files to the repository (keep folder structure).
3. Open the Actions tab and run **Build MEISHI Android APK**.
4. Download the `MEISHI-debug-apk` artifact from the completed workflow.

The workflow builds a debug APK. It is a test build, not a Play Store release.
No Microsoft password or app secret is stored in this project.

## OCR engine
Uses ML Kit Text Recognition v2 Japanese model and Latin model dependencies. The first quality test currently invokes the Japanese recognizer. We will compare the result against the same sample card before adding field extraction.
