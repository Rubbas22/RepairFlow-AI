package com.rubbas.repairflow.activities;

import java.util.Locale;

/** Fixed replies for standalone phrases. All other messages go to the intent model. */
final class ConversationReplies {
    private ConversationReplies() {}

    static String forMessage(String message) {
        String key = message.toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{P}\\s]+", " ").trim();
        switch (key) {
            case "tumhara kaam kya hai":
            case "tumhara kam kia ha":
            case "tumhara kaam kia hai":
            case "tm kis liye ho":
            case "tum kya karte ho":
            case "tum kia krty ho":
            case "tum kaun ho":
            case "tum kon ho":
            case "aap kaun hain":
            case "aap kya kar sakte hain":
            case "tum meri madad kaise kar sakte ho":
            case "tum meri help kaise kar sakte ho":
            case "main tum se kya pooch sakta hoon":
            case "तुम्हारा काम क्या है":
            case "तुम कौन हो":
            case "تمہارا کام کیا ہے":
            case "تم کون ہو":
                return "Main RepairFlow ka AI assistant hoon. Main tumhein bata sakta hoon ke tumhari repair kahan tak pohanchi hai, kitne kharchay ka andaza hai aur device pickup ke liye tayyar hai ya nahi. Live status ke liye internet chahiye.";
            case "who are you":
            case "what is your job":
            case "what can you do":
            case "how can you help me":
            case "what do you do":
                return "I'm the RepairFlow AI assistant. I can check your repair progress, estimated cost and whether your device is ready for pickup. Live updates need an internet connection.";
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
            case "ok":
            case "okay":
            case "اوکے":
            case "او کے":
            case "ओके":
                return "Yes!";
            case "theek hai":
            case "theek ha":
            case "theek hy":
            case "theek he":
            case "theek h":
            case "thik hai":
            case "thik ha":
            case "thk hai":
            case "thk ha":
            case "thk hy":
            case "thk h":
            case "ٹھیک ہے":
            case "ठीक है":
                return "Theek ho gaya. Aur koi kaam?";
            case "aaj ke liye itna hi":
            case "aj ke liye itna hi":
            case "aj k liye itna hi":
            case "aaj k liye itna hi":
            case "aaj ke liye itna he":
            case "آج کے لیے اتنا ہی":
            case "آج کے لئے اتنا ہی":
            case "आज के लिए इतना ही":
                return "Bye!";
            case "bye":
            case "ok bye":
            case "okay bye":
            case "okbye":
            case "bye bye":
            case "goodbye":
            case "good bye":
            case "اوکے بائے":
            case "اوکے بای":
            case "ओके बाय":
            case "بائے":
            case "بای":
            case "बाय":
                return "Goodbye! Tum jab chaho mujh se help le sakte ho. Main hamesha tumhari madad ke liye yahan hoon.";
            case "allah hafiz":
            case "allahhafiz":
            case "allah hafiz ji":
            case "allah haafiz":
            case "allah hafiz bye":
            case "allah hafiz dost":
            case "allah hafiz g":
            case "allah hafez":
            case "allahafiz":
            case "alahafiz":
            case "alhafiz":
            case "al hafiz":
            case "ok allah hafiz":
            case "okay allah hafiz":
            case "اللہ حافظ":
            case "اللہحافظ":
            case "الحافظ":
            case "अल्लाह हाफिज":
            case "अल्लाह हाफ़िज़":
            case "अल्हाफिज":
                return "Allah Hafiz! Tum kabhi bhi mujh se help le sakte ho.";
            default:
                return null;
        }
    }
}
