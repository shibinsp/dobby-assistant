package app.uprex.dobby;

import java.text.Normalizer;
import java.util.regex.*;

final class Tamil {
    static final String[] units = {"பூஜ்ஜியம்","ஒன்று","இரண்டு","மூன்று","நான்கு","ஐந்து","ஆறு","ஏழு","எட்டு","ஒன்பது","பத்து","பதினொன்று","பன்னிரண்டு","பதின்மூன்று","பதினான்கு","பதினைந்து","பதினாறு","பதினேழு","பதினெட்டு","பத்தொன்பது"};
    static final String[] tens = {"","","இருபது","முப்பது","நாற்பது","ஐம்பது","அறுபது","எழுபது","எண்பது","தொண்ணூறு"};
    static final String[] hundreds = {"","நூறு","இருநூறு","முந்நூறு","நானூறு","ஐந்நூறு","அறுநூறு","எழுநூறு","எண்ணூறு","தொள்ளாயிரம்"};
    static String words(long n) {
        if(n<20) return units[(int)n];
        if(n<100) {
            String base=tens[(int)n/10];
            if(n%10==0) return base;
            return base.substring(0,base.length()-2)+(n>=90?"ற்று ":"த்து ")+words(n%10);
        }
        if(n<1000) {
            String base=hundreds[(int)n/100];
            if(n%100==0) return base;
            return (n>=900?"தொள்ளாயிரத்து ":base.substring(0,base.length()-2)+"ற்று ")+words(n%100);
        }
        long scale=n>=10000000?10000000:n>=100000?100000:1000;
        String label=scale==1000?"ஆயிரம்":scale==100000?"லட்சம்":"கோடி";
        if(n%scale!=0 && scale!=10000000) label=label.substring(0,label.length()-2)+"த்து";
        return words(n/scale)+" "+label+(n%scale==0?"":" "+words(n%scale));
    }

    static String normalize(String input) {
        String s=Normalizer.normalize(input,Normalizer.Form.NFC);
        Matcher m=Pattern.compile("-?[0-9]+(?:\\.[0-9]+)?").matcher(s);
        StringBuffer output=new StringBuffer();
        while(m.find()) {
            String[] parts=m.group().replace("-","").split("\\.");
            StringBuilder number=new StringBuilder(m.group().startsWith("-")?"கழித்தல் ":"");
            if(parts[0].length()<16) number.append(words(Long.parseLong(parts[0])));
            else for(char c:parts[0].toCharArray()) number.append(units[c-'0']).append(" ");
            if(parts.length>1) {
                number.append(" புள்ளி");
                for(char c:parts[1].toCharArray()) number.append(" ").append(units[c-'0']);
            }
            m.appendReplacement(output,number.toString());
        }
        m.appendTail(output);
        return output.toString().replaceAll("[^\\u0B80-\\u0BFF ,.?!]"," ").replaceAll(" +"," ").trim();
    }
}
