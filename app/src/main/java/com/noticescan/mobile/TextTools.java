package com.noticescan.mobile;
import java.util.*;
final class TextTools {
    private TextTools(){}
    static List<String> chunks(String text,int max){
        if(max<2)throw new IllegalArgumentException();
        ArrayList<String> out=new ArrayList<>();int from=0;
        while(from<text.length()){
            int end=Math.min(text.length(),from+max);
            if(end<text.length()){
                if(Character.isLowSurrogate(text.charAt(end)))end--;
                int min=from+max/2, best=-1;
                for(int i=end;i>min;i--)if(Character.isWhitespace(text.charAt(i-1))){best=i;break;}
                if(best>from)end=best;
            }
            out.add(text.substring(from,end));from=end;
        }
        return out;
    }
}
