# Finora Supabase deployment

## Project setup

1. Open the Supabase project configured by Finora.
2. Execute `schema.sql` in the Supabase SQL Editor.
3. In Authentication → Providers → Email, enable email/password authentication.
4. Choose whether email confirmation is required. If enabled, users must verify their email before signing in.
5. Configure Authentication → URL Configuration with your production Site URL and the app's verified password-reset redirect URI once the deep-link handler is enabled.
6. Configure production SMTP for reliable password-reset and verification emails.
7. Keep only the publishable key in the Android app. Never place a service_role or secret API key in the APK.

## Data security

- All financial tables must keep Row Level Security enabled.
- Every row must be scoped to the authenticated owner with `auth.uid() = user_id`.
- Never disable RLS to work around a client-side error.
- Never grant anonymous access to financial records.
- Review Supabase Auth rate limits and abuse protection before release.

## Release verification

- Verify schema and policies are applied to the correct project.
- Register and verify a test account through the app.
- Test create, read, update and delete for each financial table.
- Test offline entry, reconnect, retry and duplicate prevention.
- Test two-device sync and simultaneous edits.
- Test that a second user cannot read or change the first user's rows.
- Test password recovery on a real Android device.
- Configure a production signing keystore in GitHub Actions before publishing a release APK.
