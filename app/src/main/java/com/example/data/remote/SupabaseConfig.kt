package com.example.data.remote

/**
 * Supabase public client configuration. The publishable key is designed for client apps.
 * RLS policies, not key secrecy, protect user data. Never add a service_role key here.
 */
internal object SupabaseConfig {
    const val URL = "https://mmwnjpvwnbanmbuvznvs.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_Q-SGwnbNU4es5r98zVaVJA_xEmSo6wI"
}
