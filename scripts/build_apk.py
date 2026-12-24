#!/usr/bin/env python3
"""Offline Android APK builder for Meridian (aapt2 + kotlinc + ECJ + D8 + apksigner)."""
import os, sys, shutil, subprocess, zipfile, glob, json, argparse

ROOT=os.environ.get('MERIDIAN_TOOLCHAIN', '/tmp/toolchain')
JAVA=os.environ.get('JAVA_BIN', ROOT+'/jdk_extract/jdk4py/java-runtime/bin/java')
AAPT2=os.environ.get('AAPT2', ROOT+'/sdk/build-tools/34.0.0/aapt2')
ZIPALIGN=os.environ.get('ZIPALIGN', ROOT+'/sdk/build-tools/34.0.0/zipalign')
ANDROID_JAR=os.environ.get('ANDROID_JAR', ROOT+'/minapk/package/tools/android.jar')
ECJ_JAR=ROOT+'/minapk/package/tools/ecj-3.45.0.jar'
D8_JAR=ROOT+'/minapk/package/tools/d8.jar'
APKSIGNER_JAR=ROOT+'/minapk/package/tools/apksigner.jar'
COMPOSE_PLUGIN=ROOT+'/composecompiler/org/jetbrains/kotlin/kotlin-compose-compiler-plugin-embeddable/2.0.21/kotlin-compose-compiler-plugin-embeddable-2.0.21.jar'
KOTLIN_CP=open(ROOT+'/kotlinc_cp.txt').read().strip()
M2=ROOT+'/m2'
KOTLIN_STDLIB=M2+'/org/jetbrains/kotlin/kotlin-stdlib/2.0.21/kotlin-stdlib-2.0.21.jar'
COROUTINES=ROOT+'/kcompiler/package/lib/kotlinx-coroutines-core-jvm.jar'
EXTRA_JARS=[
 ROOT+'/lccompat.jar',
 ROOT+'/aospax/androidx/arch/core/core-common/2.0.0-beta01/core-common-2.0.0-beta01.jar',
]

# Compose 1.7.0 / Material3 1.3.0 / Activity 1.9.0 / Core 1.13.1 / Lifecycle 2.8.3
LIBS = [
 ('androidx.core','core','1.13.1','core-1.13.1.aar'),
 ('androidx.core','core-ktx','1.13.1','core-ktx-1.13.1.aar'),
 ('androidx.annotation','annotation-experimental','1.4.0','annotation-experimental-1.4.0.aar'),
 ('androidx.activity','activity','1.9.0','activity-1.9.0.aar'),

 ('androidx.activity','activity-compose','1.9.0','activity-compose-1.9.0.aar'),
 ('androidx.savedstate','savedstate','1.2.1','savedstate-1.2.1.aar'),
 ('androidx.lifecycle','lifecycle-runtime-android','2.8.3','lifecycle-runtime-android-2.8.3.aar'),
 ('androidx.lifecycle','lifecycle-runtime-compose-android','2.8.3','lifecycle-runtime-compose-android-2.8.3.aar'),
 ('androidx.lifecycle','lifecycle-viewmodel-android','2.8.3','lifecycle-viewmodel-android-2.8.3.aar'),
 ('androidx.lifecycle','lifecycle-viewmodel-compose-android','2.8.3','lifecycle-viewmodel-compose-android-2.8.3.aar'),
 ('androidx.lifecycle','lifecycle-viewmodel-savedstate','2.8.3','lifecycle-viewmodel-savedstate-2.8.3.aar'),
 ('androidx.compose.animation','animation-android','1.7.0','animation-android-1.7.0.aar'),
 ('androidx.compose.animation','animation-core-android','1.7.0','animation-core-android-1.7.0.aar'),
 ('androidx.compose.foundation','foundation-android','1.7.0','foundation-android-1.7.0.aar'),
 ('androidx.compose.foundation','foundation-layout-android','1.7.0','foundation-layout-android-1.7.0.aar'),
 ('androidx.compose.material','material-android','1.7.0','material-android-1.7.0.aar'),
 ('androidx.compose.material','material-icons-core-android','1.7.0','material-icons-core-android-1.7.0.aar'),
 ('androidx.compose.material','material-ripple-android','1.7.0','material-ripple-android-1.7.0.aar'),
 ('androidx.compose.material3','material3-android','1.3.0','material3-android-1.3.0.aar'),
 ('androidx.compose.runtime','runtime-android','1.7.0','runtime-android-1.7.0.aar'),
 ('androidx.compose.runtime','runtime-saveable-android','1.7.0','runtime-saveable-android-1.7.0.aar'),
 ('androidx.compose.ui','ui-android','1.7.0','ui-android-1.7.0.aar'),
 ('androidx.compose.ui','ui-geometry-android','1.7.0','ui-geometry-android-1.7.0.aar'),
 ('androidx.compose.ui','ui-graphics-android','1.7.0','ui-graphics-android-1.7.0.aar'),
 ('androidx.compose.ui','ui-text-android','1.7.0','ui-text-android-1.7.0.aar'),
 ('androidx.compose.ui','ui-unit-android','1.7.0','ui-unit-android-1.7.0.aar'),
 ('androidx.compose.ui','ui-util-android','1.7.0','ui-util-android-1.7.0.aar'),
]

def run(cmd, **kw):
    print('+', ' '.join(cmd) if isinstance(cmd,list) else cmd, flush=True)
    return subprocess.run(cmd, check=True, **kw)

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('--project', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--keystore', required=True)
    ap.add_argument('--alias', required=True)
    ap.add_argument('--storepass', required=True)
    ap.add_argument('--keypass', required=True)
    ap.add_argument('--version-code', default='1')
    ap.add_argument('--version-name', default='1.0')
    ap.add_argument('--debug', action='store_true')
    args=ap.parse_args()
    proj=os.path.abspath(args.project)
    out=os.path.abspath(args.out)
    build=os.path.join(proj,'build','meridian')
    shutil.rmtree(build,ignore_errors=True)
    for d in ['res','gen','classes','dex','apk','libs']:
        os.makedirs(os.path.join(build,d),exist_ok=True)

    # Extract AARs
    classpath_jars=[]
    aar_res_dirs=[]
    for g,a,v,fn in LIBS:
        p=os.path.join(M2,g.replace('.','/'),a,v,fn)
        if not os.path.isfile(p): raise RuntimeError('Missing AAR: '+p)
        ed=os.path.join(build,'libs',a+'-'+v)
        with zipfile.ZipFile(p) as z: z.extractall(ed)
        cj=os.path.join(ed,'classes.jar')
        if os.path.isfile(cj): classpath_jars.append(cj)
        if os.path.isdir(os.path.join(ed,'res')): aar_res_dirs.append(os.path.join(ed,'res'))
        for asset in ['assets','jni','lib']:
            src=os.path.join(ed,asset)
            if os.path.isdir(src): shutil.copytree(src,os.path.join(build,'apk',asset),dirs_exist_ok=True)

    # Merge resources: app first (priority), then AARs
    res=os.path.join(build,'res')
    def copy_res(src):
        for dp,_,fs in os.walk(src):
            rel=os.path.relpath(dp,src)
            dst=os.path.join(res,rel)
            os.makedirs(dst,exist_ok=True)
            for f in fs:
                d=os.path.join(dst,f)
                if not os.path.exists(d): shutil.copy2(os.path.join(dp,f),d)
    copy_res(os.path.join(proj,'src','main','res'))
    for d in aar_res_dirs: copy_res(d)

    manifest=os.path.join(proj,'src','main','AndroidManifest.xml')
    compiled=os.path.join(build,'res.zip')
    manifest=os.path.join(proj,'src','main','AndroidManifest.xml')
    if args.version_code != '1' or args.version_name != '1.0':
        s=open(manifest).read()
        import re
        s=re.sub(r'android:versionCode="[^"]*"', 'android:versionCode="%s"' % args.version_code, s)
        s=re.sub(r'android:versionName="[^"]*"', 'android:versionName="%s"' % args.version_name, s)
        patched=os.path.join(build,'AndroidManifest.xml')
        open(patched,'w').write(s)
        manifest=patched
    run([AAPT2,'compile','--dir',res,'-o',compiled])
    resources_apk=os.path.join(build,'apk','resources.apk')
    run([AAPT2,'link','-o',resources_apk,'-I',ANDROID_JAR,
         '--manifest',manifest,'--java',os.path.join(build,'gen'),
         '--auto-add-overlay','--min-sdk-version','26','--target-sdk-version','35',
         '--version-code',args.version_code,'--version-name',args.version_name,
         compiled])

    # Compile all Java (generated R.java + any app Java)
    java_files=glob.glob(os.path.join(build,'gen','**','*.java'),recursive=True)
    java_files+=glob.glob(os.path.join(proj,'src','main','java','**','*.java'),recursive=True)
    jcp=':'.join([ANDROID_JAR]+classpath_jars+EXTRA_JARS)
    if java_files:
        run([JAVA,'-jar',ECJ_JAR,'-source','8','-target','8','-encoding','UTF-8',
             '-nowarn','-bootclasspath',ANDROID_JAR,'-classpath',jcp,
             '-d',os.path.join(build,'classes')]+java_files)

    # Compile Kotlin
    kt_files=glob.glob(os.path.join(proj,'src','main','java','**','*.kt'),recursive=True)
    kt_files+=glob.glob(os.path.join(proj,'src','main','kotlin','**','*.kt'),recursive=True)
    kcp=':'.join([ANDROID_JAR,os.path.join(build,'classes'),KOTLIN_STDLIB,COROUTINES]+classpath_jars+EXTRA_JARS)
    if kt_files:
        run([JAVA,'-cp',KOTLIN_CP,'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
             '-no-stdlib','-no-reflect','-jvm-target','1.8','-language-version','2.0',
             '-Xplugin='+COMPOSE_PLUGIN,'-classpath',kcp,
             '-d',os.path.join(build,'classes')]+kt_files)

    # Dex everything
    classes=glob.glob(os.path.join(build,'classes','**','*.class'),recursive=True)
    prog_inputs=classes+classpath_jars+EXTRA_JARS+[KOTLIN_STDLIB,COROUTINES]
    dexdir=os.path.join(build,'dex')
    run([JAVA,'-cp',D8_JAR,'com.android.tools.r8.D8','--release','--min-api','26',
         '--lib',ANDROID_JAR,'--output',dexdir]+prog_inputs)
    dexes=sorted(glob.glob(os.path.join(dexdir,'classes*.dex')))
    with zipfile.ZipFile(resources_apk) as rz:
        entries={i.filename: rz.read(i.filename) for i in rz.infolist()}

    # Package unsigned APK (deterministic-ish order, STORED for dex, DEFLATED for res)
    unsigned=os.path.join(build,'app-unsigned.apk')
    with zipfile.ZipFile(unsigned,'w') as z:
        for name,data in entries.items():
            zi=zipfile.ZipInfo(name)
            zi.compress_type=zipfile.ZIP_STORED if name.endswith('.dex') else zipfile.ZIP_DEFLATED
            z.writestr(zi,data)
        for dp,_,fs in os.walk(os.path.join(build,'apk')):
            for f in fs:
                full=os.path.join(dp,f)
                if full==resources_apk: continue
                name=os.path.relpath(full,os.path.join(build,'apk'))
                if name in entries: continue
                zi=zipfile.ZipInfo(name)
                zi.compress_type=zipfile.ZIP_STORED if (name.endswith('.so') or name.endswith('.dex')) else zipfile.ZIP_DEFLATED
                zi.external_attr=0o644<<16
                z.writestr(zi,open(full,'rb').read())
        for d in dexes:
            zi=zipfile.ZipInfo(os.path.basename(d))
            zi.compress_type=zipfile.ZIP_STORED
            z.writestr(zi,open(d,'rb').read())

    aligned=os.path.join(build,'app-aligned.apk')
    run([ZIPALIGN,'-f','4',unsigned,aligned])
    run([JAVA,'-jar',APKSIGNER_JAR,'sign',
         '--ks',args.keystore,'--ks-key-alias',args.alias,
         '--ks-pass','pass:'+args.storepass,'--key-pass','pass:'+args.keypass,
         '--v1-signing-enabled','true','--v2-signing-enabled','true',
         '--v3-signing-enabled','false','--v4-signing-enabled','false',
         '--out',out,aligned])
    run([JAVA,'-jar',APKSIGNER_JAR,'verify','--verbose',out])
    print('APK:',out,os.path.getsize(out),'bytes')

if __name__=='__main__': main()
