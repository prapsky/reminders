package app.reminders;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.util.Arrays;
import java.util.Base64;
import java.util.regex.Pattern;

/** The curve of web push: the server's own key pair and a browser's subscription key are points on it. */
final class P256 {
    static final ECParameterSpec CURVE = curve();
    private static final Pattern BASE64URL = Pattern.compile("[A-Za-z0-9_-]*");

    private P256() {}

    /** The bytes of base64url without padding, or null when the text is not that or has another length. */
    static byte[] decode(String text, int length) {
        if (text.length() != (length * 4 + 2) / 3 || !BASE64URL.matcher(text).matches()) {
            return null;
        }
        return Base64.getUrlDecoder().decode(text);
    }

    /** The point of an uncompressed key (0x04, x, y), or null when the text is none. */
    static ECPoint point(String text) {
        byte[] bytes = decode(text, 65);
        if (bytes == null || bytes[0] != 4) {
            return null;
        }
        var x = new BigInteger(1, Arrays.copyOfRange(bytes, 1, 33));
        var y = new BigInteger(1, Arrays.copyOfRange(bytes, 33, 65));
        BigInteger p = ((ECFieldFp) CURVE.getCurve().getField()).getP();
        boolean onCurve = x.compareTo(p) < 0
                && y.compareTo(p) < 0
                && y.multiply(y).subtract(x.pow(3).add(CURVE.getCurve().getA().multiply(x))
                        .add(CURVE.getCurve().getB())).mod(p).signum() == 0;
        return onCurve ? new ECPoint(x, y) : null;
    }

    private static ECParameterSpec curve() {
        try {
            var parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp256r1"));
            return parameters.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
