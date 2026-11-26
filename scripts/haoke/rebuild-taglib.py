"""Rebuild the TagLib JNI library from pinned public sources, retaining wrapper bytecode/API."""
import argparse, hashlib, json, os, shutil, subprocess, tarfile, zipfile
from pathlib import Path, PurePosixPath

def digest(path): return hashlib.sha256(path.read_bytes()).hexdigest()

def extract(archive,destination):
    destination.mkdir(parents=True,exist_ok=True)
    with tarfile.open(archive) as source:
        for member in source:
            parts=PurePosixPath(member.name).parts[1:]
            if not parts: continue
            assert '..' not in parts and not member.name.startswith('/')
            target=destination.joinpath(*parts)
            assert target.resolve().is_relative_to(destination.resolve())
            if member.isdir(): target.mkdir(parents=True,exist_ok=True)
            elif member.isfile():
                target.parent.mkdir(parents=True,exist_ok=True)
                with source.extractfile(member) as content: target.write_bytes(content.read())
            else:
                # No untrusted links are created in a build directory.
                raise ValueError('Unsupported archive entry: '+member.name)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--inputs',type=Path,required=True)
    p.add_argument('--work',type=Path,required=True)
    p.add_argument('--upstream-aar',type=Path,required=True)
    p.add_argument('--sdk',type=Path,default=Path(os.environ.get('ANDROID_HOME',str(Path(os.environ.get('LOCALAPPDATA',''))/'Android/Sdk'))))
    args=p.parse_args()
    project=Path(__file__).resolve().parents[2]
    manifest=json.loads((project/'third_party/source-lock.json').read_text('utf-8'))
    selected={item['name']:item for item in manifest['inputs'] if item['name'] in {'taglib-android-wrapper','taglib-native','utfcpp'}}
    assert len(selected)==3
    for item in selected.values(): assert digest(args.inputs/item['file'])==item['sha256']
    args.work.mkdir(parents=True,exist_ok=True)
    wrapper=args.work/'wrapper'
    extract(args.inputs/selected['taglib-android-wrapper']['file'],wrapper)
    native=wrapper/'src/main/cpp/taglib'
    extract(args.inputs/selected['taglib-native']['file'],native)
    extract(args.inputs/selected['utfcpp']['file'],native/'3rdparty/utfcpp')
    cmake_file=wrapper/'src/main/cpp/CMakeLists.txt'
    cmake_text=cmake_file.read_text('utf-8')
    assert 'cmake_minimum_required(VERSION 4.1.2)' in cmake_text
    cmake_file.write_text(cmake_text.replace('cmake_minimum_required(VERSION 4.1.2)','cmake_minimum_required(VERSION 3.31.6)',1),'utf-8')
    ndk=args.sdk/'ndk/29.0.14206865'
    cmake=args.sdk/'cmake/3.31.6/bin/cmake.exe'
    ninja=cmake.parent/'ninja.exe'
    assert cmake.exists() and ninja.exists() and (ndk/'build/cmake/android.toolchain.cmake').exists()
    record={'version':'1.0.6-haoke.1','wrapperCommit':selected['taglib-android-wrapper']['revision'],
        'taglibCommit':selected['taglib-native']['revision'],'utfcppCommit':selected['utfcpp']['revision'],
        'upstreamAarSha256':digest(args.upstream_aar),'ndk':'29.0.14206865','cmake':'3.31.6','androidApi':23,
        'stl':'c++_static','patch':'Wrapper CMake minimum 4.1.2 -> 3.31.6; no other wrapper source edits.',
        'sourceHashes':{name:item['sha256'] for name,item in selected.items()},'abis':{}}
    libraries={}
    for abi in ('arm64-v8a','armeabi-v7a','x86_64','x86'):
        build=args.work/('build-'+abi)
        prefix=f'-ffile-prefix-map={args.work.as_posix()}=/usr/src/haoke-taglib -fdebug-prefix-map={args.work.as_posix()}=/usr/src/haoke-taglib'
        command=[str(cmake),'-S',str(wrapper/'src/main/cpp'),'-B',str(build),'-G','Ninja',
            '-DCMAKE_MAKE_PROGRAM='+str(ninja),'-DCMAKE_TOOLCHAIN_FILE='+str(ndk/'build/cmake/android.toolchain.cmake'),
            '-DANDROID_ABI='+abi,'-DANDROID_PLATFORM=android-23','-DANDROID_STL=c++_static',
            '-DCMAKE_BUILD_TYPE=Release','-DCMAKE_POSITION_INDEPENDENT_CODE=ON','-DBUILD_SHARED_LIBS=OFF',
            '-DBUILD_TESTING=OFF','-DBUILD_BINDINGS=OFF','-DBUILD_EXAMPLES=OFF','-DCMAKE_CXX_STANDARD=17',
            '-DCMAKE_C_FLAGS='+prefix,'-DCMAKE_CXX_FLAGS='+prefix]
        log=args.work/('native-'+abi+'.log')
        with log.open('w',encoding='utf-8') as output:
            result=subprocess.run(command,stdout=output,stderr=subprocess.STDOUT)
            if not result.returncode:
                result=subprocess.run([str(cmake),'--build',str(build),'--parallel','4'],stdout=output,stderr=subprocess.STDOUT)
        if result.returncode: raise RuntimeError(f'Native build failed for {abi}; inspect {log}')
        library=build/'libtaglib.so'
        assert library.read_bytes()[:4]==b'\x7fELF'
        libraries[abi]=library
        record['abis'][abi]={'sizeBytes':library.stat().st_size,'sha256':digest(library)}
        print(json.dumps({'builtAbi':abi,**record['abis'][abi]}),flush=True)
    destination=project/'third_party/taglib-haoke-1.0.6.aar'
    with zipfile.ZipFile(args.upstream_aar) as upstream, zipfile.ZipFile(destination,'w',zipfile.ZIP_DEFLATED) as output:
        for name in upstream.namelist():
            if not name.startswith('jni/') and not name.endswith('/'):
                info=zipfile.ZipInfo(name,(2026,11,26,0,0,0)); info.compress_type=zipfile.ZIP_DEFLATED
                output.writestr(info,upstream.read(name))
        for abi,library in libraries.items():
            info=zipfile.ZipInfo(f'jni/{abi}/libtaglib.so',(2026,11,26,0,0,0)); info.compress_type=zipfile.ZIP_DEFLATED
            output.writestr(info,library.read_bytes())
    record['aar']={'file':destination.name,'sizeBytes':destination.stat().st_size,'sha256':digest(destination)}
    record['recipeSha256']=digest(Path(__file__))
    (project/'third_party/taglib-build.json').write_text(json.dumps(record,indent=2)+'\n','utf-8')
    licenses=project/'app/src/main/assets/licenses'
    for original,name in [(wrapper/'LICENSE','TaglibAndroid-Apache2.txt'),(native/'COPYING.LGPL','TaglibNative-LGPL.txt'),
        (native/'COPYING.MPL','TaglibNative-MPL.txt'),(native/'3rdparty/utfcpp/LICENSE','UtfCpp-LICENSE.txt')]:
        assert original.is_file(); (licenses/name).write_bytes(original.read_bytes())
    print(json.dumps(record['aar']),flush=True)

if __name__=='__main__': main()
