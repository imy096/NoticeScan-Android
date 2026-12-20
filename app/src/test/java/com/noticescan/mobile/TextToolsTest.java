package com.noticescan.mobile;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;
public class TextToolsTest {
 @Test public void chunksPreserveText(){String input="Attention : vérifier les pièces. ".repeat(150)+"\n终点";List<String> chunks=TextTools.chunks(input,1000);assertTrue(chunks.size()>1);assertEquals(input,String.join("",chunks));for(String s:chunks)assertTrue(s.length()<=1000);}
 @Test public void noSplitSurrogate(){String input="a".repeat(9)+"😀"+"x";List<String> chunks=TextTools.chunks(input,10);assertEquals(input,String.join("",chunks));assertFalse(Character.isHighSurrogate(chunks.get(0).charAt(chunks.get(0).length()-1)));}
 @Test public void empty(){assertTrue(TextTools.chunks("",1000).isEmpty());}
}
