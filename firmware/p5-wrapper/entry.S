.section .image.header,"ax"
.global _start
_start:
 b entry
 .word 0
 .quad 0x80000
 .quad image_end
 .quad 0,0,0,0
 .word 0x644d5241
 .word 0
.section .image.entry,"ax"
entry:
 mov x9,sp
 adr x10,stack_top
 mov sp,x10
 stp x19,x20,[sp,#-32]!
 stp x9,x30,[sp,#16]
 mov x19,x0
 bl uavf_fix_fdt
 adr x2,invalid
 cmp w0,#1
 b.ne 1f
 adr x2,patched
 b 3f
1:
 cmp w0,#0
 b.ne 3f
 adr x2,unchanged
3:
 mov x1,#0x3f8
4:
 ldrb w3,[x2],#1
 cbz w3,5f
 strb w3,[x1]
 b 4b
5:
 mov x0,x19
 ldp x9,x30,[sp,#16]
 ldp x19,x20,[sp],#32
 mov sp,x9
 mov x1,xzr
 mov x2,xzr
 mov x3,xzr
 dsb sy
 b uboot_start
patched: .asciz "UAVF_FDT_PCI_FIX version=5 patched=1 low-window=2C000000+02000000\r\nWRAPPER: entering U-Boot\r\n"
unchanged: .asciz "UAVF_FDT_PCI_FIX version=5 patched=0 no-exact-match\r\nWRAPPER: entering U-Boot\r\n"
invalid: .asciz "UAVF_FDT_PCI_FIX version=5 patched=0 validation-failed\r\nWRAPPER: entering U-Boot\r\n"
