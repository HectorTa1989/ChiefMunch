# iOS GitHub Actions Build Setup

This document explains how to set up GitHub Actions to build iOS IPAs from Windows.

## Required GitHub Secrets

You need to add the following secrets to your GitHub repository (Settings → Secrets and variables → Actions):

### 1. IOS_CERTIFICATE_BASE64
Your iOS distribution certificate in base64 format.

**How to generate:**
```bash
# On macOS
base64 -i YourCertificate.p12 | pbcopy
```

**Where to get it:**
- Go to Apple Developer Portal → Certificates, Identifiers & Profiles
- Download your distribution certificate (`.p12` file)
- Convert to base64 using the command above

### 2. IOS_CERTIFICATE_PASSWORD
The password you set when exporting your `.p12` certificate.

### 3. IOS_PROVISIONING_PROFILE_BASE64
Your provisioning profile in base64 format.

**How to generate:**
```bash
# On macOS
base64 -i YourProfile.mobileprovision | pbcopy
```

**Where to get it:**
- Go to Apple Developer Portal → Certificates, Identifiers & Profiles
- Download your provisioning profile (`.mobileprovision` file)
- Convert to base64 using the command above

### 4. IOS_TEAM_ID
Your Apple Developer Team ID.

**How to find it:**
- Go to Apple Developer Portal → Account
- Look for "Team ID" in the membership details
- Format: 10-character alphanumeric string (e.g., `ABCD123456`)

## Distribution Methods

The workflow supports three distribution methods:

### Ad-Hoc (for testing)
- Requires device UDIDs added to provisioning profile
- Can install on specific devices without App Store
- Valid for 1 year

### App Store (for public release)
- Requires App Store Connect setup
- For public distribution via App Store
- Requires app review

### Enterprise (for internal distribution)
- Requires Apple Developer Enterprise Program ($299/year)
- Can distribute to any device within organization
- No App Store review required

## How to Trigger Builds

### Manual Trigger
1. Go to Actions tab in GitHub
2. Select "Build iOS IPA" workflow
3. Click "Run workflow"
4. Choose distribution method (ad-hoc, app-store, or enterprise)
5. Click "Run workflow"

### Automatic Trigger
Builds automatically trigger on:
- Push to `main` or `develop" branches
- Changes to `ios/` directory
- Changes to workflow file itself

## Downloading the IPA

After the build completes:
1. Go to the Actions tab
2. Click on the completed workflow run
3. Scroll down to "Artifacts" section
4. Download `ChiefMunch-iOS-[method].ipa`

## Installing the IPA

### For Ad-Hoc builds:
1. Send the IPA to your test device (email, AirDrop, etc.)
2. On the device, open the IPA file
3. Go to Settings → General → VPN & Device Management
4. Trust the developer certificate
5. The app will install

### For App Store builds:
1. Upload IPA to App Store Connect
2. Submit for review
3. Once approved, available for download

## Troubleshooting

### Certificate/Profile Issues
- Ensure certificate and profile are valid (not expired)
- Verify Team ID matches your developer account
- Check that bundle ID in Xcode matches provisioning profile

### Build Failures
- Check the Actions logs for specific error messages
- Ensure Xcode version compatibility
- Verify all dependencies are properly installed

### Signing Issues
- Make sure certificate password is correct
- Verify provisioning profile includes your test devices (for ad-hoc)
- Check that signing identity matches certificate type

## Security Notes

- Never commit certificates or provisioning profiles to git
- Rotate certificates regularly (Apple recommends yearly)
- Use separate certificates for development and distribution
- Limit access to GitHub secrets to trusted collaborators
