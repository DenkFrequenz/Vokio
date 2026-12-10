package de.sascha.voice;
import java.io.*;
public class TypingPreservationChecks {
public static void main(String[] args)throws Exception{
PredictiveLexicon lex=new PredictiveLexicon(new FileInputStream(args[0]+"/de.lex"),"de");PredictiveContext ctx=new PredictiveContext(new FileInputStream(args[0]+"/de.context.json"));
String[] words={"sog","lies","riet","rohr","rast","hast","kann","denn","den","seit","seid","ward","wurde","wäre","gäbe","ginge","sähe","tue","tu","tust","bär","bären","beere","beeren","eh","nee","jo","mal","halt","eben","wohl","heuer","moin","servus","tschüss","fei","net","grad","nix","Akku","Hülle","Diktat","Wischgeste","Tastendruck","Textfeld","Birk","Sascha","Jonathan","Threema","Motorola","Vokio","Mara","Lina","Lena","Nils","Jona","Jörn","Ole","Ulf","Enno","Enya","Siri","Alexa","Benno","Timo","Tina","Lars","Mats","Finn","Anja","Edda","Falk","Elke","Rolf","Ute","Leif","Maik","Sven","Tom","Tim","Jan","Kai","Neo","Ada","Ida","Thea","Lio","Mio"};
int changed=0;for(String word:words) for(String before:new String[]{"","ich ","du ","wir "}){PredictiveLexicon.Candidate c=lex.fastCorrection(word,before,ctx);if(c!=null&&!PredictiveLexicon.normalize(c.text).equals(PredictiveLexicon.normalize(word))){changed++;System.out.println("FALSE "+before+word+" -> "+c.text);}}
if(changed>0)throw new AssertionError("Unwanted word replacements: "+changed);System.out.println("Fast boundary independent preservation "+words.length*4+" PASS");
}}
