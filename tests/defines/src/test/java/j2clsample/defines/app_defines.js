goog.module('app.defines');

const jre = goog.require('jre');

/** @define {boolean} */
const debug = goog.define('app.debug', true);

/** @define {number} */
const retries = goog.define('app.retries', 0);

/** @define {string} */
const version = goog.define('app.version', 'unknown');

/** @define {string} */
const label = goog.define('app.label', 'unknown');

jre.addSystemPropertyFromGoogDefine('app.debug', String(debug));
jre.addSystemPropertyFromGoogDefine('app.retries', String(retries));
jre.addSystemPropertyFromGoogDefine('app.version', version);
jre.addSystemPropertyFromGoogDefine('app.label', label);

exports = {
    debug,
    retries,
    version,
    label,
};
