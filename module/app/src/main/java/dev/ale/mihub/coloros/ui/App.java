package dev.ale.mihub.coloros.ui;

import android.app.Application;

/** Starts the link to the hooked apps once per process. */
public final class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppleModel.load(this);
        Client.start(this);
    }
}
