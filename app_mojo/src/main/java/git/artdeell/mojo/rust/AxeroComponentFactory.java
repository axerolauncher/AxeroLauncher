package git.artdeell.mojo.rust;

import android.app.Activity;
import android.app.AppComponentFactory;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ContentProvider;
import android.content.Intent;
import android.os.Build;

import androidx.annotation.RequiresApi;

/**
 * Lets the embedded Rust engine's components (declared in Axero's manifest
 * under their original class names, io.github.juanluci.starling.*) be
 * instantiated from the engine dex inside Axero's own process, instead of
 * from a separately installed app. Everything else uses the normal loader.
 *
 * AppComponentFactory exists on Android 9+ (API 28); the manifest only
 * references this class, and Rust Mode checks the API level before launch.
 */
@RequiresApi(Build.VERSION_CODES.P)
public class AxeroComponentFactory extends AppComponentFactory {

    private static boolean isEngineClass(String className) {
        return className != null && className.startsWith(RustEngineManager.ENGINE_PACKAGE + ".");
    }

    @Override
    public Activity instantiateActivity(ClassLoader cl, String className, Intent intent)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (isEngineClass(className)) {
            // Direct launch: set engine flags in this (:rust_game)
            // process before the activity loads its native library.
            try {
                RustDirectLaunch.applyEnvironment(currentApplicationContext());
            } catch (Throwable ignored) {}
            ClassLoader engine = RustEngineManager.classLoader(
                    currentApplicationContext());
            try { return (Activity) engine.loadClass(className).newInstance(); } catch (Throwable t) { throw new ClassNotFoundException(className, t); }
        }
        return super.instantiateActivity(cl, className, intent);
    }

    @Override
    public Service instantiateService(ClassLoader cl, String className, Intent intent)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (isEngineClass(className)) {
            ClassLoader engine = RustEngineManager.classLoader(currentApplicationContext());
            try { return (Service) engine.loadClass(className).newInstance(); } catch (Throwable t) { throw new ClassNotFoundException(className, t); }
        }
        return super.instantiateService(cl, className, intent);
    }

    @Override
    public ContentProvider instantiateProvider(ClassLoader cl, String className)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (isEngineClass(className)) {
            ClassLoader engine = RustEngineManager.classLoader(currentApplicationContext());
            try { return (ContentProvider) engine.loadClass(className).newInstance(); } catch (Throwable t) { throw new ClassNotFoundException(className, t); }
        }
        return super.instantiateProvider(cl, className);
    }

    @Override
    public BroadcastReceiver instantiateReceiver(ClassLoader cl, String className, Intent intent)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (isEngineClass(className)) {
            ClassLoader engine = RustEngineManager.classLoader(currentApplicationContext());
            try { return (BroadcastReceiver) engine.loadClass(className).newInstance(); } catch (Throwable t) { throw new ClassNotFoundException(className, t); }
        }
        return super.instantiateReceiver(cl, className, intent);
    }

    private static android.content.Context currentApplicationContext() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object app = activityThread.getMethod("currentApplication").invoke(null);
            return (android.content.Context) app;
        } catch (Exception e) {
            throw new IllegalStateException("No application context for Rust engine", e);
        }
    }
}
