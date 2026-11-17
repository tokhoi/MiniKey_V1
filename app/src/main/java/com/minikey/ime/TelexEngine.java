package com.minikey.ime;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Offline Vietnamese Telex composer. Intentionally small and deterministic. */
public final class TelexEngine {
    private TelexEngine() {}

    // Each row: base, acute, grave, hook, tilde, dot.
    private static final String[][] V = {
        {"a","á","à","ả","ã","ạ"}, {"ă","ắ","ằ","ẳ","ẵ","ặ"},
        {"â","ấ","ầ","ẩ","ẫ","ậ"}, {"e","é","è","ẻ","ẽ","ẹ"},
        {"ê","ế","ề","ể","ễ","ệ"}, {"i","í","ì","ỉ","ĩ","ị"},
        {"o","ó","ò","ỏ","õ","ọ"}, {"ô","ố","ồ","ổ","ỗ","ộ"},
        {"ơ","ớ","ờ","ở","ỡ","ợ"}, {"u","ú","ù","ủ","ũ","ụ"},
        {"ư","ứ","ừ","ử","ữ","ự"}, {"y","ý","ỳ","ỷ","ỹ","ỵ"}
    };

    private static class Vowel {
        int group, tone;
        Vowel(int g, int t) { group=g; tone=t; }
    }
    private static Vowel lookup(char c) {
        String s = String.valueOf(Character.toLowerCase(c));
        for (int g=0; g<V.length; g++) for (int t=0; t<6; t++) {
            if (V[g][t].equals(s)) return new Vowel(g,t);
        }
        return null;
    }
    private static char compose(int group, int tone, boolean upper) {
        char c = V[group][tone].charAt(0);
        return upper ? Character.toUpperCase(c) : c;
    }
    private static int targetGroup(int g, char typed) {
        switch (Character.toLowerCase(typed)) {
            case 'a': return g == 0 ? 2 : -1;
            case 'e': return g == 3 ? 4 : -1;
            case 'o': return g == 6 ? 7 : -1;
            case 'w':
                if (g == 0) return 1;
                if (g == 6) return 8;
                if (g == 9) return 10;
                return -1;
            default: return -1;
        }
    }
    private static int toneIndex(char key) {
        switch (Character.toLowerCase(key)) {
            case 's': return 1;
            case 'f': return 2;
            case 'r': return 3;
            case 'x': return 4;
            case 'j': return 5;
            default: return -1;
        }
    }
    public static boolean isLetter(char c) {
        return Character.isLetter(c) || c=='đ' || c=='Đ';
    }
    /** Adds one Latin key to a live composition; handles aa aw ee oo ow uw dd and s f r x j. */
    public static String add(String word, char typed, boolean telex) {
        if (!telex) return word + typed;
        if (word.isEmpty()) return String.valueOf(typed);
        char low = Character.toLowerCase(typed);
        if (low=='d' && Character.toLowerCase(word.charAt(word.length()-1))=='d') {
            char prev=word.charAt(word.length()-1);
            return word.substring(0,word.length()-1) + (Character.isUpperCase(prev)?'Đ':'đ');
        }
        if (low=='a' || low=='e' || low=='o' || low=='w') {
            // Modification applies to the most recent suitable vowel; 'w' may follow consonants.
            for (int i=word.length()-1; i>=0; i--) {
                Vowel v=lookup(word.charAt(i));
                if (v==null) {
                    if (low=='w' && i>=word.length()-2) continue;
                    break;
                }
                int group=targetGroup(v.group,low);
                if (group>=0 && (low=='w' || i==word.length()-1)) {
                    return replace(word,i,compose(group,v.tone,Character.isUpperCase(word.charAt(i))));
                }
                if (low!='w') break;
            }
        }
        int tone=toneIndex(low);
        if (tone>0) {
            int at=chooseToneTarget(word);
            if (at>=0) {
                String base=clearTone(word);
                at=chooseToneTarget(base);
                Vowel v=lookup(base.charAt(at));
                return replace(base,at,compose(v.group,tone,Character.isUpperCase(base.charAt(at))));
            }
        }
        return word+typed;
    }
    private static String replace(String s, int index, char c) {
        return s.substring(0,index)+c+s.substring(index+1);
    }
    private static String clearTone(String w) {
        StringBuilder out=new StringBuilder(w);
        for(int i=0;i<w.length();i++) {
            Vowel v=lookup(w.charAt(i));
            if(v!=null && v.tone>0) out.setCharAt(i,compose(v.group,0,Character.isUpperCase(w.charAt(i))));
        }
        return out.toString();
    }
    private static int chooseToneTarget(String word) {
        List<Integer> indexes=new ArrayList<>();
        for(int i=0;i<word.length();i++) if(lookup(word.charAt(i))!=null) indexes.add(i);
        if(indexes.isEmpty()) return -1;
        // Prefer the marked nucleus in compound vowels: iê, yê, uô, ươ.
        for(int i:indexes) {
            int group=lookup(word.charAt(i)).group;
            if(group==4 || group==7 || group==8) return i;
        }
        if(indexes.size()==1) return indexes.get(0);
        // In "quá" and "giá", u/i acts as a semivowel after q/g.
        if(indexes.size()>=2) {
            int first=indexes.get(0);
            String lower=word.toLowerCase(Locale.ROOT);
            if(first>0 && lower.charAt(first-1)=='q' &&
                    lookup(word.charAt(first)).group==9) indexes.remove(0);
            else if(first>0 && lower.charAt(first-1)=='g' &&
                    lookup(word.charAt(first)).group==5) indexes.remove(0);
        }
        if(indexes.size()==1) return indexes.get(0);
        // In "thủy", the y carries the tone. Otherwise use the vowel nucleus
        // at the start of common two-vowel clusters: chào, múa, mía, khỏe.
        String simple=stripMarks(word).toLowerCase(Locale.ROOT);
        if(simple.contains("uy")) {
            for (int i:indexes) if (lookup(word.charAt(i)).group==11) return i;
        }
        if(indexes.size()==2) return indexes.get(0);
        return indexes.get(indexes.size()/2);
    }
    private static String stripMarks(String in) {
        StringBuilder out=new StringBuilder();
        for(char c:in.toCharArray()) {
            Vowel v=lookup(c);
            if(v!=null) {
                int g=v.group;
                if(g==1 || g==2) g=0;
                if(g==4) g=3;
                if(g==7 || g==8) g=6;
                if(g==10) g=9;
                out.append(compose(g,0,Character.isUpperCase(c)));
            } else out.append(c);
        }
        return out.toString();
    }
    public static String simplify(String value) {
        String decomp=Normalizer.normalize(value,Normalizer.Form.NFD);
        return decomp.replaceAll("\\p{M}+", "").replace('đ','d').replace('Đ','D').toLowerCase(Locale.ROOT);
    }
}
