package com.ragdemo.ingest;

import java.util.regex.Pattern;

/** 轻量正则脱敏（邮箱/大陆手机/大陆身份证占位），非审计级检测；由 {@code rag.behavior.pii-mask-on-ingest} 控制。 */
public final class PiiMasker {

    private static final Pattern EMAIL = Pattern.compile(
            "[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"
    );
    private static final Pattern CN_MOBILE = Pattern.compile("(?<![0-9])1[3-9]\\d{9}(?![0-9])");
    private static final Pattern CN_ID = Pattern.compile(
            "\\b[1-9]\\d{5}(18|19|20)\\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])\\d{3}[0-9Xx]\\b"
    );

    private PiiMasker() {}

    public static String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String s = EMAIL.matcher(text).replaceAll("[EMAIL]");
        s = CN_MOBILE.matcher(s).replaceAll("[PHONE]");
        s = CN_ID.matcher(s).replaceAll("[ID]");
        return s;
    }
}
