package com.fuxi.douyinsurfacefix;

import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed module for the carplay/IoT builds of Douyin (抖音短视频, com.ss.android.ugc.aweme).
 *
 * Two independent problems are addressed:
 *
 * 1) Endless loading spinner: NetInitializer.waitingForNetInitialize() is synchronized and waits
 *    on the CookieManager/TTNet init future. When that future never completes (WebView init
 *    stalls on the watch), the caller keeps the NetInitializer class lock forever and every
 *    network thread deadlocks; TTNetInit.sITTNetDepend is never set and requests fail with
 *    "sITTNetDepend is null".  We initialise TTNet ourselves and skip the blocking wait.
 *
 * 2) Black video / audio only / whole page black after the app returns from the background:
 *    CarplaySurfaceView releases the framework-owned Surface in surfaceDestroyed(), so the
 *    SurfaceView never re-creates it; VideoControlViewHolder then starts the player with a null
 *    surface.  We skip the harmful release() and re-attach a valid surface before doOnReady().
 *
 * Field names differ between app versions, so they are resolved by type instead of by name.
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "AwemeFix";
    private static final String PKG = "com.ss.android.ugc.aweme";

    private static final String CLS_VCVH = "com.ss.android.ugc.aweme.feed.adapter.VideoControlViewHolder";
    private static final String CLS_SURFACEVIEW = "com.ss.android.ugc.aweme.feed.widget.CarplaySurfaceView";
    private static final String CLS_TEXTUREVIEW = "com.ss.android.ugc.aweme.feed.widget.KeepSurfaceTextureView";
    private static final String CLS_PAGER = "com.ss.android.ugc.aweme.common.widget.VerticalViewPager";

    private static Handler sMain;

    private static Field fSurface;
    private static Field fSv;
    private static Field fTv;
    private static Field fPager;
    private static Method mDispatch;

    private static final int[] DELAYS_MS = {400, 1100, 2200};

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!PKG.equals(lp.packageName)) {
            return;
        }
        sMain = new Handler(Looper.getMainLooper());

        // 1) network init deadlock - independent of the feed classes, install first
        try {
            hookTTNet(lp.classLoader);
        } catch (Throwable t) {
            Log.w(TAG, "hookTTNet failed", t);
        }
        try {
            hookNetInitDeadlock(lp.classLoader);
        } catch (Throwable t) {
            Log.w(TAG, "hookNetInitDeadlock failed", t);
        }

        // 2) video surface handling - version tolerant, never fatal
        try {
            hookFeed(lp.classLoader);
        } catch (Throwable t) {
            Log.w(TAG, "feed hooks skipped", t);
        }

        // 3) replace the "teen" tab with "nearby" (同城)
        try {
            hookCarplayTabs(lp.classLoader);
        } catch (Throwable t) {
            Log.w(TAG, "tab hook skipped", t);
        }

        // 4) credit line at the bottom of the settings page
        try {
            hookSettingsFooter(lp.classLoader);
        } catch (Throwable t) {
            Log.w(TAG, "footer hook skipped", t);
        }

        Log.i(TAG, "module loaded (v3)");
    }

    // ------------------------------------------------------------------ feed / surface

    private static void hookFeed(ClassLoader cl) {
        Class<?> vcvh = XposedHelpers.findClass(CLS_VCVH, cl);
        Class<?> svCls = XposedHelpers.findClass(CLS_SURFACEVIEW, cl);
        Class<?> tvCls = null;
        Class<?> pagerCls = null;
        try {
            tvCls = XposedHelpers.findClass(CLS_TEXTUREVIEW, cl);
        } catch (Throwable ignored) {
        }
        try {
            pagerCls = XposedHelpers.findClass(CLS_PAGER, cl);
        } catch (Throwable ignored) {
        }

        fSurface = findFieldByType(vcvh, Surface.class);
        fSv = findFieldByType(vcvh, svCls);
        fTv = tvCls == null ? null : findFieldByType(vcvh, tvCls);
        fPager = pagerCls == null ? null : findFieldByType(vcvh, pagerCls);
        Log.i(TAG, "fields surface=" + fSurface + " sv=" + fSv + " tv=" + fTv + " pager=" + fPager);

        Method dispatch = null;
        Method doOnReady = null;
        for (Method m : vcvh.getDeclaredMethods()) {
            if (m.getReturnType() != void.class) {
                continue;
            }
            Class<?>[] p = m.getParameterTypes();
            String n = m.getName();
            if (p.length == 1 && p[0] == boolean.class && ("D".equals(n) || "a".equals(n))) {
                dispatch = m;
            } else if (p.length == 2 && p[0] == boolean.class && p[1] == boolean.class
                    && ("a".equals(n) || "M".equals(n))) {
                dispatch = m;
            } else if (p.length == 2 && p[0] == boolean.class && p[1] != boolean.class
                    && ("E".equals(n) || "a".equals(n))) {
                doOnReady = m;
            }
        }
        // fall back to signature based lookup if the names changed again
        if (doOnReady == null) {
            for (Method m : vcvh.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getReturnType() == void.class && p.length == 2 && p[0] == boolean.class
                        && p[1] != boolean.class) {
                    doOnReady = m;
                    break;
                }
            }
        }
        if (dispatch == null) {
            for (Method m : vcvh.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getReturnType() == void.class && p.length == 1 && p[0] == boolean.class) {
                    dispatch = m;
                    break;
                }
            }
        }
        if (dispatch != null) {
            mDispatch = dispatch;
            mDispatch.setAccessible(true);
        }
        if (doOnReady == null || fSurface == null) {
            Log.w(TAG, "feed classes not compatible, surface fix disabled");
        } else {
            XposedBridge.hookMethod(doOnReady, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object holder = param.thisObject;
                    try {
                        if (surfaceValid(holder)) {
                            return;
                        }
                        boolean changed = ensureSurface(holder);
                        if (changed) {
                            Log.i(TAG, "doOnReady: surface re-attached");
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "doOnReady patch failed", t);
                    }
                }
            });
        }

        try {
            XposedBridge.hookAllMethods(vcvh, "n", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    scheduleResumeFix(param.thisObject);
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.hookAllMethods(vcvh, "onFragmentResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    scheduleResumeFix(param.thisObject);
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            Class<?> cb = XposedHelpers.findClass(CLS_VCVH + "$1", cl);
            XposedBridge.hookAllMethods(cb, "surfaceCreated", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object holder = outerOf(param.thisObject, vcvh);
                    if (holder != null) {
                        scheduleResumeFix(holder);
                    }
                }
            });
        } catch (Throwable ignored) {
        }

        hookSurfaceRelease(svCls);
        hookRightMenuLayout(vcvh, cl);
    }

    /**
     * Move the right action bar (avatar / like / comment / favorite / more) down and add
     * vertical spacing between its items. The bar is a LinearLayout (right_menu_ll) pinned
     * to the very top of the page, which looks cramped on a square watch screen.
     */
    private static void hookRightMenuLayout(final Class<?> vcvh, ClassLoader cl) {
        final Field itemField = findFieldByType(vcvh, View.class);
        if (itemField == null) {
            Log.w(TAG, "itemView field not found, right menu tweak disabled");
            return;
        }
        final Class<?> aweme = XposedHelpers.findClass("com.ss.android.ugc.aweme.feed.model.Aweme", cl);
        int hooked = 0;
        for (Method m : vcvh.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getReturnType() == void.class && p.length >= 2 && p[0] == aweme && p[1] == boolean.class) {
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            applyRightMenuLayout((View) itemField.get(param.thisObject));
                        } catch (Throwable t) {
                            Log.w(TAG, "right menu tweak failed", t);
                        }
                    }
                });
                hooked++;
            }
        }
        Log.i(TAG, "right menu bind hooks: " + hooked);
    }

    private static void applyRightMenuLayout(View item) {
        if (item == null) {
            return;
        }
        String pkg = item.getContext().getPackageName();
        View bar = item.findViewById(item.getResources().getIdentifier("right_menu_ll", "id", pkg));
        if (bar == null) {
            return;
        }
        float d = item.getResources().getDisplayMetrics().density;
        // 1) whole bar down by 24px so the avatar is not glued to the very top
        bar.setTranslationY(24f);
        // 2) each item one step lower than the previous one -> 3px bigger gaps
        String[] ids = {"avatar_layout", "digg_layout", "comment_layout", "collect_layout", "interactive_layout"};
        for (int i = 0; i < ids.length; i++) {
            View v = item.findViewById(item.getResources().getIdentifier(ids[i], "id", pkg));
            if (v != null) {
                v.setTranslationY(i * 3f);
            }
        }
        // 3) the floating music button sits right under the bar; push it down a bit and shrink
        //    it so the taller bar does not overlap it
        View music = item.findViewById(item.getResources().getIdentifier("music_cover_container", "id", pkg));
        if (music != null) {
            music.setTranslationY(38f);
            music.setScaleX(0.8f);
            music.setScaleY(0.8f);
        }
    }

    /**
     * Replace the "青少年" (teen) tab with "同城" (nearby).
     *
     * The carplay feed builds its top tab strip from AwemeSettingsIncSDK.getTabDataList():
     * each entry is a CarplayTabInfo(tabDef, tabTitle, isDefault). For accounts that the
     * server flags as minors the first entry is ("teen", "青少年"); for everyone else it is
     * ("nearby", "同城"). The fragment pager is created from the same list, so rewriting the
     * two getters is enough: the "teen" entry turns into the nearby feed (feed type 7,
     * event homepage_nearby) and the tab label becomes 同城.
     */
    private static void hookCarplayTabs(ClassLoader cl) {
        final Class<?> tabInfo = XposedHelpers.findClass(
                "com.ss.android.ugc.aweme.setting.type.CarplayTabInfo", cl);
        XposedBridge.hookAllMethods(tabInfo, "getTabDef", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if ("teen".equals(param.getResult())) {
                    param.setResult("nearby");
                    Log.i(TAG, "tab teen -> nearby");
                }
            }
        });
        XposedBridge.hookAllMethods(tabInfo, "getTabTitle", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object def = XposedHelpers.getObjectField(param.thisObject, "tabDef");
                    if ("teen".equals(def)) {
                        param.setResult("同城");
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        Log.i(TAG, "carplay tab hook installed");
    }

    /**
     * Append a small credit line at the very bottom of the carplay settings page.
     * The page is a ScrollView whose child LinearLayout holds the setting rows; the last row is
     * si_car_play_user_protocal, so the footer is added right after it.
     */
    private static void hookSettingsFooter(ClassLoader cl) {
        final Class<?> act = XposedHelpers.findClass(
                "com.ss.android.ugc.aweme.carplay.setting.view.CarplaySettingActivity", cl);
        XposedBridge.hookAllMethods(act, "onResume", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(final MethodHookParam param) {
                final Object activity = param.thisObject;
                sMain.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            addSettingsFooter((android.app.Activity) activity);
                        } catch (Throwable t) {
                            Log.w(TAG, "add footer failed", t);
                        }
                    }
                });
            }
        });
        Log.i(TAG, "settings footer hook installed");
    }

    private static void addSettingsFooter(android.app.Activity activity) {
        String pkg = activity.getPackageName();
        int id = activity.getResources().getIdentifier("si_car_play_user_protocal", "id", pkg);
        if (id == 0) {
            return;
        }
        View anchor = activity.findViewById(id);
        if (anchor == null || !(anchor.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup parent = (ViewGroup) anchor.getParent();
        if (parent.findViewWithTag("fuxi_footer") != null) {
            return;
        }
        float d = activity.getResources().getDisplayMetrics().density;
        android.widget.TextView tv = new android.widget.TextView(activity);
        tv.setText("此版本修改者：芙席");
        tv.setTextColor(0xFF8A8A8E);
        tv.setTextSize(11f);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setPadding(0, (int) (14 * d), 0, (int) (22 * d));
        tv.setTag("fuxi_footer");
        parent.addView(tv);
        Log.i(TAG, "settings footer added");
    }

    private static Field findFieldByType(Class<?> clazz, Class<?> type) {
        for (Field f : clazz.getDeclaredFields()) {
            if (f.getType() == type) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }
    private static void hookSurfaceRelease(final Class<?> csv) {
        try {
            int hooked = 0;
            for (Method m : csv.getDeclaredMethods()) {
                if (!"a".equals(m.getName()) || !Modifier.isStatic(m.getModifiers())) {
                    continue;
                }
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1 || !csv.isAssignableFrom(p[0]) || m.getReturnType() != void.class) {
                    continue;
                }
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Object view = param.args[0];
                        try {
                            for (Field f : view.getClass().getDeclaredFields()) {
                                if (f.getType() == Surface.class) {
                                    f.setAccessible(true);
                                    Object cached = f.get(view);
                                    if (cached != null) {
                                        f.set(view, null);
                                        Log.i(TAG, "skipped Surface.release() " + cached);
                                    }
                                    break;
                                }
                            }
                            param.setResult(null);
                        } catch (Throwable t) {
                            Log.w(TAG, "release hook failed", t);
                        }
                    }
                });
                hooked++;
            }
            Log.i(TAG, "release() hook installed: " + hooked);
        } catch (Throwable t) {
            Log.w(TAG, "hookSurfaceRelease failed", t);
        }
    }

    private static Object outerOf(Object inner, Class<?> type) {
        if (inner == null) {
            return null;
        }
        if (type.isInstance(inner)) {
            return inner;
        }
        for (Field f : inner.getClass().getDeclaredFields()) {
            if (type.isAssignableFrom(f.getType())) {
                try {
                    f.setAccessible(true);
                    return f.get(inner);
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static void scheduleResumeFix(final Object holder) {
        if (holder == null || sMain == null || fSurface == null) {
            return;
        }
        for (int i = 0; i < DELAYS_MS.length; i++) {
            sMain.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (ensureSurface(holder)) {
                            dispatch(holder);
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "resume fix failed", t);
                    }
                }
            }, DELAYS_MS[i]);
        }
    }

    private static boolean surfaceValid(Object holder) {
        try {
            Surface s = (Surface) fSurface.get(holder);
            return s != null && s.isValid();
        } catch (Throwable t) {
            return false;
        }
    }

    private static void dispatch(Object holder) {
        if (mDispatch == null) {
            return;
        }
        try {
            if (mDispatch.getParameterTypes().length == 1) {
                mDispatch.invoke(holder, Boolean.TRUE);
            } else {
                mDispatch.invoke(holder, Boolean.TRUE, Boolean.FALSE);
            }
        } catch (InvocationTargetException e) {
            Log.w(TAG, "dispatch threw", e.getCause());
        } catch (Throwable t) {
            Log.w(TAG, "dispatch failed", t);
        }
    }

    private static boolean ensureSurface(Object holder) {
        try {
            Surface cur = (Surface) fSurface.get(holder);
            if (cur != null && cur.isValid()) {
                return false;
            }
            Surface found = null;
            if (fSv != null) {
                View sv = (View) fSv.get(holder);
                if (sv != null && sv.getVisibility() == View.VISIBLE) {
                    Surface cs = (Surface) XposedHelpers.callMethod(sv, "getSurface");
                    if (cs != null && cs.isValid()) {
                        found = cs;
                    }
                }
            }
            if (found == null && fTv != null) {
                View tv = (View) fTv.get(holder);
                if (tv instanceof TextureView) {
                    TextureView ttv = (TextureView) tv;
                    if (ttv.getVisibility() == View.VISIBLE && ttv.isAvailable()) {
                        SurfaceTexture st = ttv.getSurfaceTexture();
                        if (st != null) {
                            found = new Surface(st);
                        }
                    }
                }
            }
            if (found == null) {
                return false;
            }
            fSurface.set(holder, found);
            Log.i(TAG, "surface re-attached: " + found);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "ensureSurface failed", t);
            return false;
        }
    }

    // ------------------------------------------------------------------ TTNet

    private static void hookTTNet(final ClassLoader cl) {
        final Class<?> ttnetInit = XposedHelpers.findClass("com.bytedance.ttnet.TTNetInit", cl);
        final Field depend = XposedHelpers.findField(ttnetInit, "sITTNetDepend");
        TTNET_DEPEND_FIELD = depend;
        Method getter = null;
        for (Method m : ttnetInit.getDeclaredMethods()) {
            if ("getTTNetDepend".equals(m.getName()) && m.getParameterTypes().length == 0) {
                getter = m;
                break;
            }
        }
        if (getter == null) {
            Log.w(TAG, "getTTNetDepend not found");
            return;
        }
        XposedBridge.hookMethod(getter, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    if (depend.get(null) != null) {
                        return;
                    }
                    triggerTtnetInit(cl);
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        return;
                    }
                    Log.i(TAG, "TTNet not initialised, waiting (" + Thread.currentThread().getName() + ")");
                    for (int i = 0; i < 60; i++) {
                        if (depend.get(null) != null) {
                            Log.i(TAG, "TTNet ready after " + (i * 100) + "ms");
                            return;
                        }
                        Thread.sleep(100);
                    }
                    Log.w(TAG, "TTNet still not ready after 6s");
                } catch (Throwable t) {
                    Log.w(TAG, "ttnet hook failed", t);
                }
            }
        });
        Log.i(TAG, "ttnet hook installed");
    }

    private static final java.util.concurrent.atomic.AtomicBoolean TTNET_INIT =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private static volatile Field TTNET_DEPEND_FIELD;

    private static void hookNetInitDeadlock(final ClassLoader cl) {
        final Class<?> ni = XposedHelpers.findClass(
                "com.ss.android.ugc.aweme.net.cronet.NetInitializer", cl);
        Method wait = XposedHelpers.findMethodExact(ni, "waitingForNetInitialize");
        XposedBridge.hookMethod(wait, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Field f = TTNET_DEPEND_FIELD;
                    if (f == null) {
                        return;
                    }
                    if (f.get(null) == null) {
                        triggerTtnetInit(cl);
                        for (int i = 0; i < 20 && f.get(null) == null; i++) {
                            Thread.sleep(100);
                        }
                    }
                    if (f.get(null) != null) {
                        param.setResult(null);
                        Log.i(TAG, "bypassed waitingForNetInitialize (deadlock)");
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "net init deadlock hook failed", t);
                }
            }
        });
        Log.i(TAG, "net init deadlock hook installed");
    }

    private static void triggerTtnetInit(final ClassLoader cl) {
        if (!TTNET_INIT.compareAndSet(false, true)) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Object app = XposedHelpers.callStaticMethod(
                            XposedHelpers.findClass("android.app.ActivityThread", cl),
                            "currentApplication");
                    if (app == null) {
                        Log.w(TAG, "no Application for TTNet init");
                        return;
                    }
                    Class<?> ni = XposedHelpers.findClass(
                            "com.ss.android.ugc.aweme.net.cronet.NetInitializer", cl);
                    Method init = XposedHelpers.findMethodExact(ni, "initTTNet", android.content.Context.class);
                    init.setAccessible(true);
                    init.invoke(null, app);
                    Log.i(TAG, "initTTNet() invoked manually");
                } catch (Throwable t) {
                    Log.w(TAG, "manual initTTNet failed", t);
                }
            }
        }, "AwemeFix-ttnet").start();
    }
}
