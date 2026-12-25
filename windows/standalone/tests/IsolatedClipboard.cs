// SPDX-License-Identifier: GPL-3.0-only
// Only compiled into TestClipboard.exe. No access to the system clipboard.
using System;
using System.IO;
using System.Drawing;
using System.Threading;
using System.Runtime.InteropServices;

partial class Native {
    [DllImport("kernel32.dll")] static extern IntPtr GlobalAlloc(uint flags,UIntPtr bytes);
    static uint frame=1;
    static bool opened;
    static int attempts;
    static uint RegisterClipboardFormat(string name){return 12345;}
    static uint GetClipboardSequenceNumber(){
        if(!opened){
            if(frame==6&&attempts>=12)Environment.Exit(0);
            if(frame!=6&&(frame!=4||attempts>2))frame++;
        }
        return frame;
    }
    // Baseline image, plain text, temporarily busy bitmap, native PNG and
    // permanently busy clipboard. No window or user session is required.
    static bool IsClipboardFormatAvailable(uint format){
        return frame==2?format==2:frame==3?false:frame==5?format==12345:format==2;
    }
    static bool OpenClipboard(IntPtr window){
        if(frame==4&&++attempts<=2)return false;
        if(frame==6){attempts++;return false;}
        if(frame==5)attempts=0;
        return opened=true;
    }
    static bool CloseClipboard(){opened=false;return true;}
    static IntPtr GetClipboardData(uint format){
        if(!opened||frame<4)Environment.Exit(3);
        if(format==2){
            using(var bmp=new Bitmap(320,140)){
                using(var g=Graphics.FromImage(bmp)){g.Clear(Color.White);g.DrawString("2 + 2 = ?",SystemFonts.DefaultFont,Brushes.Black,10,10);}
                return bmp.GetHbitmap();
            }
        }
        using(var img=new Bitmap(410,170))
        using(var stream=new MemoryStream()){
            using(var g=Graphics.FromImage(img)){g.Clear(Color.White);g.DrawString("3 + 8 = ?",SystemFonts.DefaultFont,Brushes.Black,10,10);}
            img.Save(stream,System.Drawing.Imaging.ImageFormat.Png);var data=stream.ToArray();
            var h=GlobalAlloc(2,(UIntPtr)data.Length);var p=GlobalLock(h);
            Marshal.Copy(data,0,p,data.Length);GlobalUnlock(h);return h;
        }
    }
}
