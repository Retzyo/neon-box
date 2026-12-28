package com.retsyo.neonbox;

/** The app's languages, and the number or name by which each engine knows them. */
final class Lang {
    static final int RETRO = 1, WIIU = 2, XBOX = 3, SWITCH = 4, PS3 = 5;
    // libretro cores have their own menus in Brazilian Portuguese, not in the European one. The Xbox never had Russian, and its Chinese is the traditional one.
    private static final String[][] ALL = {
        {"en", "0", "1", "1", "1", "English (US)"}, {"pt-BR", "7", "9", "9", "17", "Portuguese (Brazil)"}, {"pt-PT", "7", "9", "9", "9", "Portuguese (Portugal)"}, {"es", "3", "5", "5", "14", "Spanish"}, {"it", "5", "4", "6", "4", "Italian"},
        {"ru", "9", "10", "1", "10", "Russian"}, {"ja", "1", "0", "2", "0", "Japanese"}, {"ko", "10", "7", "7", "7", "Korean"}, {"zh-CN", "12", "6", "8", "15", "Chinese (Simplified)"}};
    static String of(String lang, int engine) { for (String[] l : ALL) if (l[0].equals(lang)) return l[engine]; return ALL[0][engine]; }
    /** Portuguese comes in two kinds. Portugal, Africa and Timor get the European one, Brazil and the rest the Brazilian. "pt" is what older versions saved. */
    static String pick(String want, String l, String country) { if (want != null && !want.isEmpty()) return want.equals("pt") ? "pt-BR" : want; return l.equals("pt") ? country.matches("PT|AO|MZ|CV|GW|ST|TL") ? "pt-PT" : "pt-BR" : l.equals("zh") ? "zh-CN" : l; }
    /** Switches inside the engines read On and Off, like the app's own. */
    static String onOff(String label, String on, String off) { return label.matches("(?i)enabled|on") ? on : label.matches("(?i)disabled|off") ? off : label; }
    /** The texts of one language inside lang.json, so that nobody has to read all of them. What follows the language is still there; a JSON reader stops at the end of the object. */
    static String part(String all, String l) { int i = all.indexOf("\"" + l + "\":{"); return i < 0 ? null : all.substring(i + l.length() + 3); }
    private Lang() {}
}
