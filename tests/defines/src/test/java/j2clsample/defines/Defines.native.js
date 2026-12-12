const appDefines = goog.require('app.defines');

Defines.debugBranchTaken = function () {
    // The way native code reads a boolean define: a "false" string would be truthy here.
    if (appDefines.debug) {
        return true;
    }
    return false;
}

Defines.retriesType = function () {
    return typeof appDefines.retries;
}

Defines.retriesPlusOne = function () {
    return appDefines.retries + 1;
}

Defines.labelType = function () {
    return typeof appDefines.label;
}
