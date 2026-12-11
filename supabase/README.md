# Supabase setup for Finora

## 1. Create the database schema

1. Open the Supabase project dashboard.
2. Go to **SQL Editor** and create a new query.
3. Paste the complete contents of `schema.sql` and run it.
4. Confirm that the ten tables appear in the public schema and RLS is enabled.

The schema creates `profiles` plus the nine offline-first finance tables. Every table is keyed by the authenticated Supabase user and has an owner-only RLS policy.

## 2. Configure Google sign-in

In **Authentication → Providers → Google**, enable Google and enter the Google OAuth Web client ID and secret from the same Google Cloud OAuth project used by the Android app. Add the Supabase callback URL shown on that provider settings page to the Google OAuth client's authorized redirect URIs.

The Android app must send the Google ID token to Supabase Auth; Firebase Authentication is not used by the final integration.

## 3. Client configuration

The Android client uses only the project URL and the publishable key (or legacy anon key). These are public client credentials and must be protected by RLS. Never put the Supabase service-role key in the Android app, source code, APK, or GitHub Actions build variables.

## 4. Offline-first behavior

Room remains the local source of truth. Writes are saved locally first and marked pending. When the device is online and the user is authenticated, pending changes are sent to Supabase and cloud rows are merged back into Room. A failed sync must never delete local data.
