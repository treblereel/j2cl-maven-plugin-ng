package j2clsample.defines;

import jsinterop.annotations.JsMethod;

/** Reads the defines from app_defines.js the way native JS code does. */
public class Defines {

    @JsMethod
    public static native boolean debugBranchTaken();

    @JsMethod
    public static native String retriesType();

    @JsMethod
    public static native double retriesPlusOne();

    @JsMethod
    public static native String labelType();
}
