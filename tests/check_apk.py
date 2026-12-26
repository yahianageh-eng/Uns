"""Run with python3 tests/check_apk.py [path-to-apk]. No network used."""
import json, sys, zipfile, pathlib
apk = pathlib.Path(sys.argv[1] if len(sys.argv)>1 else "build/CairoRadio.apk")
archive = zipfile.ZipFile(apk)
assert archive.testzip() is None
def get(key):
    return json.loads(archive.read(f"assets/{key}.json"))
rows, voices, names = get("mushaf"), get("voices"), get("names")
assert len(rows)==6236 and len(voices)==10 and len(names)==114
assert len(archive.read("assets/amiri.ttf"))>100000
assert b"SIL OPEN FONT LICENSE" in archive.read("assets/OFL.txt").upper()
pages={p:[] for p in range(1,605)}
expected=[]
fallback=0
for s,(_,total) in enumerate(names,1):
    local=get(s)
    assert len(local)==total
    for n,(text,short,saadi) in enumerate(local,1):
        assert text and short and saadi
        if saadi.startswith("لم يتوفر نص مستقل"):
            assert "المختصر" in saadi and saadi.endswith(short)
            fallback+=1
        expected.append((s,n,text))
assert fallback==59
assert expected==[(r[0],r[1],r[8]) for r in rows]
assert len(expected)==len(set((s,n) for s,n,_ in expected))
assert {r[3] for r in rows}==set(range(1,31))
assert {r[4] for r in rows}==set(range(1,241))
assert sum(r[5] for r in rows)==15
last=(0,0)
for gid,(s,n,p,j,h,sajda,meccan,lines,text) in enumerate(rows,1):
    assert len(lines)==len(text.split(" "))+1
    for l in lines:
        assert 1<=l<=15 and (p,l)>=last,(gid,p,l,last)
        last=(p,l)
    pages[p].append(gid)
occupied={(r[2],l) for r in rows for l in r[7]}
for s,n,p,j,h,sajda,meccan,lines,text in rows:
    if n!=1:continue
    start=lines[0]
    if s not in [1,9]:
        assert (p,start-1) not in occupied
        occupied.add((p,start-1))
        start-=1
    title=(p,start-1) if start>1 else (p-1,15)
    assert title not in occupied
    occupied.add(title)
assert occupied=={(p,l) for p in pages for l in range(1,9 if p<=2 else 16)}
assert pages[306]==list(range(2262,2276))
assert [(rows[i-1][0],rows[i-1][1]) for i in pages[306]]==[(19,n) for n in range(12,26)]
assert rows[2261][3:5]==[16,122] and rows[2274][4]==123
assert len(set(root for _,root in voices))==len(voices)
for name,root in voices:
    assert name and root.startswith("https://cdn.islamic.network/quran/audio/") and root.endswith("/")
    assert len({root+str(i)+".mp3" for i in range(1,6237)})==6236
assert get("voices")[0][1]+"2262.mp3"=="https://cdn.islamic.network/quran/audio/128/ar.alafasy/2262.mp3"
for urls in get("chapters"):
    assert len(urls) in (0,114) and all(u.startswith("https://") for u in urls)
print("PASS: 114 surahs, 6236 exact texts, 604 pages, 30 juz, 240 quarters, 15 sajdas, all line slots and headers, 59 fallbacks, 10 voice prefixes, Maryam 12–25.")
