package dev.musicoletpresence;

import android.app.Activity;
import android.content.Context;

/**
 * Never shown. The SDK only uses its "engine activity" as a Context
 * (getApplicationContext, getPackageManager, bindService to the Discord app),
 * so an Activity wrapping the application context stands in for a real one.
 * That way presence works from a background service, with no UI open.
 */
final class ContextActivity extends Activity {
    ContextActivity(Context context) {
        attachBaseContext(context.getApplicationContext());
    }
}
