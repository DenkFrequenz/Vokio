package de.sascha.voice;

/** Layout-only normalization after the model. Never removes hyphens inside words or grammar commas. */
final class DictationStyle {
    static String apply(String text) {
        String[] lines=FormattingGuard.plainText(text).split("\n",-1);
        StringBuilder out=new StringBuilder();boolean previousList=false;
        for(String line:lines){
            line=line.replaceFirst("^\\s*[-*•]\\s+","• ");
            boolean list=line.matches("(?:• |\\d+[.)] ).*");
            if(out.length()>0){
                out.append('\n');
                if(list!=previousList&&!line.trim().isEmpty()&&out.length()>1&&out.charAt(out.length()-2)!='\n')out.append('\n');
            }
            out.append(line);previousList=list;
        }
        return out.toString().replaceAll("\n{3,}","\n\n").trim();
    }
}
