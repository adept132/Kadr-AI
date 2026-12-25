// SPDX-License-Identifier: GPL-3.0-only
'use strict';
const source = new TextDecoder().decode(Uint8Array.from(atob(document.body.dataset.content), c=>c.charCodeAt(0)));
function add(parent,tag,content) {
    const node=document.createElement(tag);
    node.textContent=content;
    parent.append(node);
    return node;
}
function render(parent,s,allowStrong) {
    const pattern=/```[^\n]*\n([\s\S]*?)```|`([^`\n]+)`|\\\[([\s\S]*?)\\\]|\\\(([\s\S]*?)\\\)|\$\$([\s\S]*?)\$\$|\$([^$\n]+)\$|\*\*([^\n]+?)\*\*|^#{1,6} +(.+)$/gm;
    let pos=0;
    for(const m of s.matchAll(pattern)) {
        parent.append(s.slice(pos,m.index));
        pos=m.index+m[0].length;
        if(m[1]!=null||m[2]!=null) add(parent,'code',m[1]??m[2]);
        else if(m[7]!=null||m[8]!=null) {
            const node=add(parent,'strong','');
            if(allowStrong) render(node,m[7]??m[8],false);
            else node.textContent=m[7]??m[8];
        } else {
            const tex=m[3]??m[4]??m[5]??m[6];
            const display=m[3]!=null||m[5]!=null;
            const node=add(parent,'span',tex);
            node.className=display?'eq block':'eq';
            try {
                if(tex.length<5000) katex.render(tex,node,{displayMode:display,trust:false,throwOnError:true,maxSize:12,maxExpand:300});
            } catch (_) { node.textContent=tex; }
        }
    }
    parent.append(s.slice(pos));
}
if(typeof katex!=='undefined'){
    render(document.body,source.replace(/^[ \t]*[-*] +/gm,'• '),true);
    document.body.dataset.ready='yes';
}
