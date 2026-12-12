package com.edupulse.personal;

import android.content.Context;
import android.content.SharedPreferences;

final class AppSettings {
    static final String URL = "url";
    static final String TOKEN = "token";
    static final String ENABLED = "enabled";
    static final String STARTED_AT = "started_at";
    static final String CONNECTION_ERROR = "connection_error";

    static SharedPreferences get(Context context) {
        return context.getSharedPreferences("edupulse_settings", Context.MODE_PRIVATE);
    }

    private AppSettings() {}
}
