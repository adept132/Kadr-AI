// SPDX-License-Identifier: GPL-3.0-only
using System;
using System.IO;
using System.Text;
using System.Linq;
using System.Security.Cryptography;
using System.Runtime.InteropServices;
using Windows.Media.Ocr;
using Windows.Graphics.Imaging;
using Windows.Storage.Streams;
using Windows.Globalization;
using System.Windows.Forms;

partial class Native {
    [DllImport("user32.dll")] static extern bool RegisterHotKey(IntPtr h,int id,uint modifiers,uint key);
    [StructLayout(LayoutKind.Sequential)]
    struct WinMessage {
        public IntPtr Window;
        public uint Msg;
        public IntPtr WParam,LParam;
        public uint Time;
        public int X,Y;
        public uint Extra;
    }
    [DllImport("user32.dll")] static extern int GetMessage(out WinMessage msg,IntPtr window,uint min,uint max);
#if !CLIP_TEST
    [DllImport("user32.dll")] static extern uint GetClipboardSequenceNumber();
    [DllImport("user32.dll")] static extern bool OpenClipboard(IntPtr window);
    [DllImport("user32.dll")] static extern bool CloseClipboard();
    [DllImport("user32.dll")] static extern bool IsClipboardFormatAvailable(uint format);
    [DllImport("user32.dll")] static extern IntPtr GetClipboardData(uint format);
    [DllImport("user32.dll", CharSet=CharSet.Unicode)] static extern uint RegisterClipboardFormat(string format);
#endif
    [DllImport("kernel32.dll")] static extern IntPtr GlobalLock(IntPtr handle);
    [DllImport("kernel32.dll")] static extern bool GlobalUnlock(IntPtr handle);
    [DllImport("kernel32.dll")] static extern UIntPtr GlobalSize(IntPtr handle);

    const int MaxFrame=32*1024*1024;
    const uint BitmapFormat=2;
    // Read only native image formats. Never deserialize arbitrary clipboard objects.
    static byte[] ReadPicture(uint png){
        if(png!=0&&IsClipboardFormatAvailable(png)){
            var handle=GetClipboardData(png);
            ulong size=handle==IntPtr.Zero?0:GlobalSize(handle).ToUInt64();
            if(size>=8&&size<=MaxFrame){
                var addr=GlobalLock(handle);
                if(addr!=IntPtr.Zero)try{
                    byte[] data=new byte[(int)size];
                    Marshal.Copy(addr,data,0,data.Length);
                    if(data[0]==137&&data[1]==80&&data[2]==78&&data[3]==71)return data;
                }finally{GlobalUnlock(handle);}
            }
        }
        if(!IsClipboardFormatAvailable(BitmapFormat)){
            if(png!=0&&IsClipboardFormatAvailable(png))throw new IOException();
            return null;
        }
        var h=GetClipboardData(BitmapFormat);
        if(h==IntPtr.Zero)throw new IOException();
        // GetClipboardData owns the handle. FromHbitmap creates an independent image.
        using(var bmp=System.Drawing.Image.FromHbitmap(h))
        using(var stream=new MemoryStream()){
            if((long)bmp.Width*bmp.Height>80000000)throw new IOException();
            bmp.Save(stream,System.Drawing.Imaging.ImageFormat.Png);
            if(stream.Length>MaxFrame)throw new IOException();
            return stream.ToArray();
        }
    }
    static int WatchClipboard(){
        uint png=RegisterClipboardFormat("PNG");
        uint previous=GetClipboardSequenceNumber();
        int retries=0;
        new System.Threading.Thread(()=>{Console.ReadLine();Environment.Exit(0);}){IsBackground=true}.Start();
        using(var output=new BinaryWriter(Console.OpenStandardOutput())){
            output.Write(0);output.Flush();
            for(;;){
                System.Threading.Thread.Sleep(100);
                uint current=GetClipboardSequenceNumber();
                if(current==previous){retries=0;continue;}
                if(!OpenClipboard(IntPtr.Zero)){
                    if(++retries<12)continue;
                    previous=current;retries=0;output.Write(-1);output.Flush();continue;
                }
                byte[] data=null;bool failed=false;
                try{
                    if(GetClipboardSequenceNumber()!=previous)data=ReadPicture(png);
                    previous=GetClipboardSequenceNumber();
                }catch(Exception){failed=true;previous=current;}
                finally{CloseClipboard();}
                retries=0;
                if(failed){output.Write(-2);output.Flush();}
                else if(data!=null){output.Write(data.Length);output.Write(data);output.Flush();}
            }
        }
    }
    static int Main(string[] args){
        try{
            if(args[0]=="watch-clipboard")return WatchClipboard();
            if(args[0]=="hotkeys"){
                bool capture=RegisterHotKey(IntPtr.Zero,1,0x4003,0x4B);
                bool monitor=RegisterHotKey(IntPtr.Zero,2,0x4003,0x4D);
                bool solve=RegisterHotKey(IntPtr.Zero,3,0x4003,0x0D);
                Console.WriteLine((capture?1:0)+(monitor?2:0)+(solve?4:0));
                new System.Threading.Thread(()=>{Console.ReadLine();Environment.Exit(0);}){IsBackground=true}.Start();
                WinMessage msg;
                while(GetMessage(out msg,IntPtr.Zero,0,0)>0)
                    if(msg.Msg==0x0312) Console.WriteLine(msg.WParam.ToInt32()==1?"capture":msg.WParam.ToInt32()==3?"solve":"monitor");
                return 0;
            }
            byte[] bytes;
            using(var m=new MemoryStream()){Console.OpenStandardInput().CopyTo(m);bytes=m.ToArray();}
            if(args[0]=="protect" || args[0]=="unprotect"){
                var scope=DataProtectionScope.CurrentUser;
                byte[] value=args[0]=="protect"?ProtectedData.Protect(bytes,null,scope):ProtectedData.Unprotect(bytes,null,scope);
                Console.OpenStandardOutput().Write(value,0,value.Length);
                return 0;
            }
            using(var stream=new InMemoryRandomAccessStream()){
                using(var writer=new DataWriter(stream)){
                    writer.WriteBytes(bytes);writer.StoreAsync().AsTask().GetAwaiter().GetResult();writer.DetachStream();
                }
                stream.Seek(0);
                var decoder=BitmapDecoder.CreateAsync(stream).AsTask().GetAwaiter().GetResult();
                using(var image=decoder.GetSoftwareBitmapAsync(BitmapPixelFormat.Bgra8,BitmapAlphaMode.Ignore).AsTask().GetAwaiter().GetResult()){
                    var engine=OcrEngine.TryCreateFromLanguage(new Language(args[1]))??OcrEngine.TryCreateFromUserProfileLanguages();
                    if(engine==null)return 3;
                    var result=engine.RecognizeAsync(image).AsTask().GetAwaiter().GetResult();
                    using(var output=new StreamWriter(Console.OpenStandardOutput(),new UTF8Encoding(false))){
                        foreach(var line in result.Lines){
                            if(line.Words.Count==0)continue;
                            output.WriteLine((int)line.Words.Min(w=>w.BoundingRect.X)+"\t"+(int)line.Words.Min(w=>w.BoundingRect.Y)+"\t"+line.Text);
                        }
                    }
                }
            }
            return 0;
        }catch(Exception ex){Console.Error.WriteLine(ex.GetType().Name);return 2;}
    }
}
