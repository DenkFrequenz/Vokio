package de.sascha.voice;
/** Dictated quantities as written text. Text logic only; no recognition, no model. */
public final class SpokenNumberChecks {
 static int checks;
 static void is(String spoken,String written){checks++;String got=SpokenNumbers.normalize(spoken);if(!written.equals(got))throw new AssertionError("„"+spoken+"“ → „"+got+"“, erwartet „"+written+"“");
  String again=SpokenNumbers.normalize(got);if(!got.equals(again))throw new AssertionError("nicht stabil: „"+got+"“ → „"+again+"“");}
 static void same(String text){is(text,text);}
 static void val(String word,long v){checks++;if(SpokenNumbers.value(word)!=v)throw new AssertionError(word+" = "+SpokenNumbers.value(word));}
 public static void main(String[] args){
  // The owner's sentence of 19.11.2026.
  is("Bei minus vier Grad fühlt sich das nicht an.","Bei -4° fühlt sich das nicht an.");
  is("Bei minus 4 Grad fühlt sich das nicht an.","Bei -4° fühlt sich das nicht an.");
  // Temperature
  is("Heute sind es vier Grad.","Heute sind es 4°.");is("Null Grad und Regen","0° und Regen");is("plus zwei Grad","+2°");is("Minus zwölf Grad Celsius draußen","-12 °C draußen");
  is("zwanzig Grad Fahrenheit","20 °F");is("vier Komma fünf Grad","4,5°");is("um 180 Grad drehen","um 180° drehen");is("ein Grad wärmer","1° wärmer");
  is("zwei bis drei Grad","2 bis 3°");is("minus zwei bis minus vier Grad","-2 bis -4°");same("in hohem Grad");same("Verbrennungen dritten Grades");
  // Percent, money, time
  is("zwanzig Prozent Rabatt","20 % Rabatt");is("null Komma fünf Prozent","0,5 %");is("ein Prozent","1 %");is("minus fünf Prozent","-5 %");is("zehn bis zwanzig Prozent","10 bis 20 %");
  is("Das kostet fünf Euro.","Das kostet 5 €.");is("dreihundertvierundzwanzig Euro und fünfzig Cent","324,50 €");is("324 Euro und 50 Cent","324,50 €");is("zehn Euro fünfzig","10,50 €");
  is("fünf Euro und fünf Cent","5,05 €");is("einen Euro","1 €");is("hundert Euro","100 €");is("fünfzig Cent","50 Cent");is("zehn Euro zwanzig Minuten später","10 € 20 Minuten später");
  is("um zehn Uhr","um 10 Uhr");is("um zehn Uhr dreißig","um 10:30 Uhr");is("um ein Uhr","um 1 Uhr");is("zwischen neun und zwölf Uhr","zwischen 9 und 12 Uhr");is("morgen um vierzehn Uhr, nein um fünfzehn Uhr","morgen um 14 Uhr, nein um 15 Uhr");
  // Other units keep their word
  is("fünf Kilometer","5 Kilometer");is("zwei Tage und drei Wochen","2 Tage und 3 Wochen");is("in zwanzig Minuten","in 20 Minuten");is("drei Komma eins vier Meter","3,14 Meter");is("anderthalb Liter","anderthalb Liter");
  same("ein Jahr");same("eine Minute");same("in einer Stunde");same("ein paar Tage");
  // Without a unit: digits as well (owner, 20.11.2026: "3 Äpfel mit der 3, nicht als Wort, sondern als Zahl")
  is("drei Äpfel, zwei Birnen und keine Bananen","3 Äpfel, 2 Birnen und keine Bananen");is("Ich habe zwei Kinder.","Ich habe 2 Kinder.");is("Ich habe drei Äpfel gekauft.","Ich habe 3 Äpfel gekauft.");is("Drei Äpfel liegen da.","3 Äpfel liegen da.");
  is("Wir treffen uns um drei, nein, um vier Uhr.","Wir treffen uns um 3, nein, um 4 Uhr.");is("zwanzig vor acht","20 vor 8");is("halb neun","halb 9");is("Viertel nach eins","Viertel nach 1");is("um eins","um 1");is("zwölf","12");is("Ich nehme zwei.","Ich nehme 2.");
  is("Wir sind zu viert und kommen mit zwei Autos.","Wir sind zu viert und kommen mit 2 Autos.");is("Drei-Zimmer-Wohnung","3-Zimmer-Wohnung");is("fünf bis zehn Minuten","5 bis 10 Minuten");is("zwei Drittel","2 Drittel");is("sieben Tage","7 Tage");is("zu sieben Leuten","zu 7 Leuten");
  is("Wir brauchen:\n- Drei Äpfel.\n- Zwei Birnen.","Wir brauchen:\n- 3 Äpfel.\n- 2 Birnen.");is("Folgendes: Zwei Dinge fehlen.","Folgendes: 2 Dinge fehlen.");is("Er sagte: „Zwei Bier, bitte.“","Er sagte: „2 Bier, bitte.“");
  // "ein" stays an article, "eins" and "null" are numbers only among numbers, after a label or as a time
  same("ein Auto");same("Ich habe einen Hund.");same("Das ist eins der besten.");same("eins nach dem anderen");same("noch eins");same("Einer von uns muss noch einmal hin.");same("null Fehler");same("null Bock");
  is("ein bis zwei Stunden","1 bis 2 Stunden");is("ein oder zwei Mal","1 oder 2 Mal");is("ein, zwei Tage","1, 2 Tage");is("drei, zwei, eins, los","3, 2, 1, los");is("Es steht drei zu null.","Es steht 3 zu 0.");is("Nummer eins","Nummer 1");is("Gleis null","Gleis 0");is("einen Grad","1°");
  // Fixed phrases, nouns and names, vague amounts
  same("unter vier Augen");same("Gib acht auf dich.");is("Gib acht Leuten Bescheid.","Gib 8 Leuten Bescheid.");same("Das lassen wir außer acht.");same("gib bitte acht auf die Stufe");same("Gebt bitte gut acht!");is("Wir haben acht.","Wir haben 8.");is("Gib mir bitte acht Schrauben.","Gib mir bitte 8 Schrauben.");is("Ich habe acht Äpfel.","Ich habe 8 Äpfel.");same("Mehl sieben");
  same("eine Zwei in Mathe");same("die Heiligen Drei Könige");same("Die Fantastischen Vier spielen.");same("zweimal");same("zu zweit");same("wir beide");
  is("hundert Leute","100 Leute");same("ein paar hundert Euro");same("mehrere tausend Menschen");is("hundert Euro plus zwanzig Euro Versand","100 € plus 20 € Versand");is("plus fünf Prozent","+5 %");
  // Dates
  is("am ersten Mai","am 1. Mai");is("der dritte Oktober","der 3. Oktober");is("bis zum einunddreißigsten Januar","bis zum 31. Januar");is("am fünfzehnten zwölften","am 15.12.");is("am achten März","am 8. März");is("am zwanzigsten Juli zweitausendsechsundzwanzig","am 20. Juli 2026");
  same("im dritten Monat");same("der erste Versuch");same("Wir achten darauf.");
  is("Ich bin fünfunddreißig.","Ich bin 35.");is("im Jahr zweitausendsechsundzwanzig","im Jahr 2026");is("neunzehnhundertachtzig","1980");
  is("Zwanzig Leute kamen.","20 Leute kamen.");same("tausend Dank");same("ein paar hundert Leute");is("einhundert Leute","100 Leute");is("zwanzig-Euro-Schein","20-Euro-Schein");
  is("zehn minus vier","10 minus 4");is("zehn minus vier Grad","10 minus 4°");is("am fünfzehnten Dezember","am 15. Dezember");same("zum dreißigsten Mal");same("hundertprozentig sicher");same("Tausende Menschen");same("Gib acht!");
  // Already written forms and other text stay
  same("-4° und 20 % und 5 € um 10:30 Uhr");same("Stairway to Heaven, four degrees");same("");is("Telefon null eins sieben eins","Telefon 0 1 7 1");is("Zeile eins\nvier Grad","Zeile 1\n4°");
  is("sieben\nProzent","7\nProzent");
  val("fünfzehnten",-1);if(SpokenNumbers.ordinal("fünfzehnten")!=15||SpokenNumbers.ordinal("erste")!=1||SpokenNumbers.ordinal("sechsten")!=6||SpokenNumbers.ordinal("einunddreißigster")!=31||SpokenNumbers.ordinal("achtzigsten")!=-1||SpokenNumbers.ordinal("dichten")!=-1)throw new AssertionError("ordinal");
  val("dreihundertvierundzwanzig",324);val("einundzwanzig",21);val("zweitausend",2000);val("eintausendeinhundertelf",1111);val("hundert",100);val("neunhundertneunundneunzigtausendneunhundertneunundneunzig",999999);val("vierten",-1);val("und",-1);val("einzig",-1);
  System.out.println(checks+" spoken number checks PASS: temperature, percent, money, time, units, ranges, plain numbers, articles, phrases, dates, untouched text; text logic only");
 }
}
