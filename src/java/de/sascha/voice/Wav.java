package de.sascha.voice;
import java.io.*;
final class Wav {
    static void header(RandomAccessFile out,long bytes)throws IOException{
        if(bytes<0||bytes>14_400_000||(bytes&1)!=0)throw new IOException("PCM size");
        long position=out.getFilePointer();out.seek(0);out.writeBytes("RIFF");integer(out,bytes+36);out.writeBytes("WAVEfmt ");integer(out,16);
        out.write(new byte[]{1,0,1,0});integer(out,24000);integer(out,48000);out.write(new byte[]{2,0,16,0});out.writeBytes("data");integer(out,bytes);out.seek(Math.max(44,position));
    }
    private static void integer(RandomAccessFile out,long value)throws IOException{for(int i=0;i<4;i++)out.write((int)(value>>(8*i))&255);}
}
