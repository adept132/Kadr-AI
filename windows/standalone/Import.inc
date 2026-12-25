// SPDX-License-Identifier: GPL-3.0-only
    int add(File source,java.util.function.Consumer<String> progress)throws Exception{
        if(source.length()>40*1024*1024)throw new Vision.Problem(Words.maximumFileSizeIs40Mb());
        String name=source.getName(),ext=name.toLowerCase(Locale.ROOT);
        boolean pdf=ext.endsWith(".pdf"),slides=ext.endsWith(".pptx"),sheets=ext.endsWith(".xlsx");
        if(files().size()>=40)throw new Vision.Problem(Words.thisSubjectAlreadyHas40Files());
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException();
        File temp=File.createTempFile("index",".tmp",directory);
        try{
            int count=0;
            try(Writer out=java.nio.file.Files.newBufferedWriter(temp.toPath());InputStream stream=new FileInputStream(source)){
                JSONObject header=new JSONObject().put("name",name).put("pdf",pdf);
                if(slides||sheets)header.put("unit",slides?Words.slide():Words.sheet());
                out.write(header+"\n");
                if(slides||sheets)count=Office.parse(stream,slides,(text,n)->{progress.accept(Words.part()+n);return blocks(out,text,n);});
                else if(pdf){
                    try(var doc=org.apache.pdfbox.Loader.loadPDF(source)){
                        var reader=new org.apache.pdfbox.text.PDFTextStripper();
                        var renderer=new org.apache.pdfbox.rendering.PDFRenderer(doc);
                        int total=doc.getNumberOfPages();
                        if(total>400)throw new Vision.Problem(Words.splitThePdfIntoPartsOf());
                        for(int i=1;i<=total;i++){
                            progress.accept(Words.page()+i+" / "+total);
                            reader.setStartPage(i);reader.setEndPage(i);String text=reader.getText(doc);
                            if(text.trim().length()<12){
                                var box=doc.getPage(i-1).getCropBox();
                                float scale=Math.min(2.4f,2600f/Math.max(box.getWidth(),box.getHeight()));
                                text=new Ocr().read(context,new Bitmap(renderer.renderImage(i-1,scale)));
                            }
                            count+=blocks(out,text,i);
                        }
                    }
                }else if(ext.endsWith(".docx")){
                    try(var zip=new ZipFile(source)){
                        var item=zip.getEntry("word/document.xml");
                        if(item==null)throw new IOException();
                        count=blocks(out,Office.xml(read(zip.getInputStream(item),16000000),new ArrayList<>(),false),0);
                    }
                }else{
                    String text=new String(read(stream,2097152),"UTF-8");
                    if(text.indexOf('\0')>=0||text.contains("\uFFFD"))throw new Vision.Problem(Words.chooseAUtf8PdfDocx());
                    count=blocks(out,text,0);
                }
            }
            if(count==0)throw new Vision.Problem(Words.noReadableTextFound());
            java.nio.file.Files.move(temp.toPath(),new File(directory,UUID.randomUUID()+".jsonl").toPath());
            return count;
        }finally{temp.delete();}
    }
