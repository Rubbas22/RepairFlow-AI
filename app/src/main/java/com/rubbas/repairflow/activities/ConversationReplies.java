package com.rubbas.repairflow.activities;

import java.util.Locale;

/** Fixed replies for standalone phrases. All other messages go to the intent model. */
final class ConversationReplies {
    private ConversationReplies() {}

    static String forMessage(String message) {
        String key = message.toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{P}\\s]+", " ").trim();
        switch (key) {
            case "hi":
            case "हाई":
            case "ہائی":
                return "Hey! Aap mujh se kya chahte hain?";
            case "assalam alaikum":
            case "assalam alaikum ji":
            case "assalam o alaikum":
            case "assalam u alaikum":
            case "assalamu alaikum":
            case "assalamualaikum":
            case "assalam alaikum wa rahmatullah":
            case "as salam alaykum":
            case "assalam aleikum":
            case "assalam o alaikum ji":
            case "assalam walekum":
            case "assalam alikum":
            case "assalam o alikum":
            case "asalam o alaikum":
            case "aoa":
            case "السلام علیکم":
            case "السلام عليكم":
            case "अस्सलाम अलैकुम":
                return "Wa Alaikum Assalam!";
            case "kaise ho":
            case "kesay ho":
            case "kaisay ho":
            case "kese ho":
            case "kasy ho":
            case "کیسے ہو":
            case "कैसे हो":
                return "Theek. Tum batao?";
            case "aaj ke liye itna hi":
            case "aj ke liye itna hi":
            case "aj k liye itna hi":
            case "aaj k liye itna hi":
            case "aaj ke liye itna he":
            case "آج کے لیے اتنا ہی":
            case "آج کے لئے اتنا ہی":
            case "आज के लिए इतना ही":
            case "bye":
            case "بائے":
            case "بای":
            case "बाय":
                return "Bye!";
            default:
                return null;
        }
    }
}
