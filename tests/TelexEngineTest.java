import com.minikey.ime.TelexEngine;
public final class TelexEngineTest {
    private static String type(String raw) {
        String word="";
        for (char c:raw.toCharArray()) word=TelexEngine.add(word,c,true);
        return word;
    }
    private static void expect(String raw,String answer) {
        String actual=type(raw);
        if(!actual.equals(answer)) throw new AssertionError(raw+" expected "+answer+" got "+actual);
        System.out.println("PASS "+raw+" => "+actual);
    }
    public static void main(String[] args) {
        expect("chaof", "chào");
        expect("tieengs", "tiếng");
        expect("Vieetj", "Việt");
        expect("hoaf", "hòa");
        expect("ddungs", "đúng");
        expect("nguwowif", "người");
        expect("cuoocs", "cuốc");
        expect("thuwr", "thử");
        expect("khoer", "khỏe");
        expect("muwas", "mứa"); // aw/uw behavior exercised; colloquial typo test
        if(!TelexEngine.simplify("Điện thoại").equals("dien thoai")) throw new AssertionError("normalize");
    }
}
