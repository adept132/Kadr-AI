# SPDX-License-Identifier: GPL-3.0-only
"""Relative luminance check for normal text and UI accents."""
def luminance(rgb):
    values=[v/255 for v in bytes.fromhex(rgb)]
    return sum(w*(v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4) for w,v in zip((.2126,.7152,.0722),values))
pairs=[("142e37 506473 006a5c a52e1d","ffffff f1f5f7"),("e7f4f3 aabfc9 72e7c5 ffad9e","1b272e 10191e"),
       ("ffffff 79efc4 d1e5e4","10363a"),("ffffff","006e5e"),("102e32","79efc4 ffcdbf"),
       ("006a5c","def5ed"),("72e7c5","203e3c")]
seen=[]
for texts,backgrounds in pairs:
    for text in texts.split():
        for bg in backgrounds.split():
            dark,light=sorted((luminance(text),luminance(bg)))
            contrast=(light+.05)/(dark+.05)
            assert contrast>=4.5,(text,bg,contrast)
            seen.append((contrast,text,bg))
print("PASS",len(seen),"pairs. Minimum",min(seen))
