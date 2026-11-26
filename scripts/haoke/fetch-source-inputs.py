"""Fetch the pinned corresponding dependency sources; never downloads an installer."""
import argparse, hashlib, json, urllib.request, io, tarfile, gzip
from pathlib import Path
from urllib.parse import urlsplit

def code_archive(raw, omitted):
    output=io.BytesIO()
    with tarfile.open(fileobj=io.BytesIO(raw),mode='r:gz') as source:
        with gzip.GzipFile(fileobj=output,mode='wb',filename='',mtime=0) as compressed:
            with tarfile.open(fileobj=compressed,mode='w',format=tarfile.PAX_FORMAT) as target:
                for member in source:
                    parts=Path(member.name).parts
                    assert not member.name.startswith('/') and '..' not in parts
                    relative='/'.join(parts[1:])
                    if any(relative.startswith(prefix) for prefix in omitted): continue
                    if ('/src/test/assets/' in '/'+relative or '/src/androidTest/assets/' in '/'+relative): continue
                    target.addfile(member,source.extractfile(member) if member.isfile() else None)
    return output.getvalue()

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output',required=True,type=Path)
    parser.add_argument('--record-hashes',action='store_true',help='Maintainer: record first verified HTTPS source hashes before publication')
    args=parser.parse_args()
    source=Path(__file__).resolve().parents[2]
    lock=source/'third_party/source-lock.json'
    manifest=json.loads(lock.read_text('utf-8'))
    args.output.mkdir(parents=True,exist_ok=True)
    for item in manifest['inputs']:
        url=urlsplit(item['url'])
        assert url.scheme=='https' and url.hostname in {'codeload.github.com','repo.maven.apache.org'} and not url.username and not url.password
        assert Path(item['file']).name==item['file']
        target=args.output/item['file']
        raw_target=args.output/item.get('downloadFile',item['file'])
        assert raw_target.name==item.get('downloadFile',item['file'])
        if not target.exists():
            if raw_target.exists(): raw=raw_target.read_bytes()
            else:
                with urllib.request.urlopen(item['url'],timeout=60) as response:
                    assert response.status==200
                    limit=500_000_000 if item['name']=='androidx-media' else 120_000_000
                    raw=response.read(limit+1)
                assert len(raw)<=limit
            raw_digest=hashlib.sha256(raw).hexdigest()
            if item.get('downloadSha256'): assert raw_digest==item['downloadSha256']
            if args.record_hashes: item['downloadSha256']=raw_digest
            if item.get('omitPrefixes'): raw=code_archive(raw,item['omitPrefixes'])
            target.write_bytes(raw)
        else: raw=target.read_bytes()
        digest=hashlib.sha256(raw).hexdigest()
        if item.get('sha256'): assert item['sha256']==digest, f"Source hash mismatch: {item['name']}"
        elif args.record_hashes: item.update(sha256=digest,sizeBytes=len(raw))
        else: raise ValueError('Unpinned source: maintainer must record its first hash')
        if args.record_hashes: lock.write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n','utf-8')
        print(json.dumps({'source':item['name'],'sizeBytes':len(raw),'sha256':digest}),flush=True)

if __name__=='__main__': main()
