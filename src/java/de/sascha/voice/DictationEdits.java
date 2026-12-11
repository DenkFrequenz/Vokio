package de.sascha.voice;

import java.util.List;

/** Bounded lexical accounting for formatting, not a proof of semantic equivalence or ASR accuracy. */
final class DictationEdits {
    private static final String[] INFLECTIONS={"","e","en","er","es","em","n","s"};
    private static final String[] GROUPS={
        " ein eine einen einem einer eines "," der die das den dem des ",
        " ist sind bin bist seid "," habe hast hat haben habt "," war waren warst wart ",
        " kann kannst können könnt "," muss musst müssen müsst ",
        " ich mich mir "," du dich dir "," wir uns "," ihr euch "
    };
    static boolean accountsFor(List<String> before,List<String> after,boolean allowDeletion,boolean allowAddition){
        boolean[] usedBefore=new boolean[before.size()],usedAfter=new boolean[after.size()];
        // Exact matches first: repeated words are accounted for separately, not collapsed to a set.
        for(int i=0;i<before.size();i++)for(int j=0;j<after.size();j++)
            if(!usedAfter[j]&&before.get(i).equals(after.get(j))){usedBefore[i]=true;usedAfter[j]=true;break;}
        int unmatchedBefore=0,unmatchedAfter=0;
        for(boolean used:usedBefore)if(!used)unmatchedBefore++;
        for(boolean used:usedAfter)if(!used)unmatchedAfter++;
        // A provider-sized rewrite is not ordinary formatting. Bound approximate matching work.
        if(unmatchedBefore>256&&!allowDeletion||unmatchedAfter>256&&!allowAddition)return false;
        if(unmatchedBefore>256||unmatchedAfter>256)return (unmatchedBefore==0||allowDeletion)&&(unmatchedAfter==0||allowAddition);
        for(int i=0;i<before.size();i++)if(!usedBefore[i])for(int j=0;j<after.size();j++)
            if(!usedAfter[j]&&equivalent(before.get(i),after.get(j))){usedBefore[i]=true;usedAfter[j]=true;break;}
        // Join/split only adjacent, still unmatched words (e.g. "Versiftemaschine").
        join(before,after,usedBefore,usedAfter);
        join(after,before,usedAfter,usedBefore);
        if(!allowDeletion)for(boolean used:usedBefore)if(!used)return false;
        if(!allowAddition)for(boolean used:usedAfter)if(!used)return false;
        return true;
    }
    private static void join(List<String> single,List<String> split,boolean[] usedSingle,boolean[] usedSplit){
        for(int i=0;i<single.size();i++)if(!usedSingle[i]){
            boolean matched=false;
            for(int j=0;j<split.size()&&!matched;j++)if(!usedSplit[j]){
                String joined="";
                for(int n=0;n<3&&j+n<split.size()&&!usedSplit[j+n];n++){
                    joined+=split.get(j+n);
                    if(n>0&&sameSpelling(single.get(i),joined)){
                        usedSingle[i]=true;for(int k=0;k<=n;k++)usedSplit[j+k]=true;matched=true;break;
                    }
                }
            }
        }
    }
    private static boolean equivalent(String a,String b){
        if(a.equals(b))return true;
        if(a.length()>128||b.length()>128)return false;
        // Never use edit distance for digits or short words: "kann"/"darf", "tot"/"rot" etc.
        if(!a.matches("\\p{L}+")||!b.matches("\\p{L}+"))return false;
        for(String group:GROUPS)if(group.contains(" "+a+" ")&&group.contains(" "+b+" "))return true;
        if(sameSpelling(a,b))return true;
        for(String left:INFLECTIONS)if(a.endsWith(left)){
            String stem=a.substring(0,a.length()-left.length());
            if(stem.length()<4&&!" rot gut neu alt groß ".contains(" "+stem+" "))continue;
            for(String right:INFLECTIONS)if(b.equals(stem+right))return true;
        }
        return false;
    }
    private static boolean sameSpelling(String a,String b){
        if(a.equals(b))return true;
        if(a.length()>128||b.length()>128)return false;
        if(a.length()<5||b.length()<5||!a.substring(0,2).equals(b.substring(0,2)))return false;
        // Only doubled consonants and one adjacent transposition, not arbitrary similar-sounding words.
        if(a.replaceAll("([bcdfghjklmnpqrstvwxyz])\\1+","$1").equals(b.replaceAll("([bcdfghjklmnpqrstvwxyz])\\1+","$1")))return true;
        if(a.length()!=b.length())return false;
        int i=0;while(i<a.length()&&a.charAt(i)==b.charAt(i))i++;
        return i+1<a.length()&&a.charAt(i)==b.charAt(i+1)&&a.charAt(i+1)==b.charAt(i)&&a.substring(i+2).equals(b.substring(i+2));
    }
}
