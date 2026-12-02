"""Build appended P5 shim; original U-Boot bytes keep their original offsets."""
from pathlib import Path
import hashlib, os, struct, subprocess, sys
root=Path(__file__).resolve().parent
original=Path(sys.argv[1]).resolve();dest=Path(sys.argv[2]).resolve();elf=dest.with_suffix('.elf')
old=original.read_bytes()
assert len(old)==1430912 and hashlib.sha256(old).hexdigest()=='93eda7c4bd54c33f85ada6f05158c74ec6f5c3232f5cba73846e5b442895f234'
subprocess.run([str(Path(os.environ['ANDROID_NDK_HOME'])/'toolchains/llvm/prebuilt/windows-x86_64/bin/clang.exe'),'-target','aarch64-none-elf','-fuse-ld=lld','-mcpu=generic','-Oz','-ffreestanding','-fpie','-fno-jump-tables','-fno-stack-protector','-ffixed-x18','-mgeneral-regs-only','-mstrict-align','-nostdlib','-static','-Wl,-no-pie','-Wl,-T,'+str(root/'layout.ld'),'-Wl,--build-id=none',str(root/'entry.S'),str(root/'fdt_fix.c'),'-o',str(elf)],check=True)
b=elf.read_bytes();off=struct.unpack_from('<Q',b,40)[0];size,num,si=struct.unpack_from('<HHH',b,58)
sh=lambda i:struct.unpack_from('<IIQQQQIIQQ',b,off+size*i)
ss=sh(si);names=b[ss[4]:ss[4]+ss[5]];new=None
for i in range(num):
 s=sh(i);name=names[s[0]:].split(b'\0')[0]
 if name==b'.image':new=bytearray(b[s[4]:s[4]+s[5]]);assert s[3]==0
 assert s[1] not in (4,9),'Unexpected ELF relocations'
assert new is not None and len(new)>len(old)
new[64:len(old)]=old[64:]
assert new[4096:len(old)]==old[4096:] and new[56:60]==b'ARMd'
assert struct.unpack_from('<Q',new,16)[0]==len(new)
dest.write_bytes(new)
print('P5 bytes:',len(new),'sha256:',hashlib.sha256(new).hexdigest())
