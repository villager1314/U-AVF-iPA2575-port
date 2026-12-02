ENTRY(_start)
SECTIONS {
 . = 0;
 .image : {
  KEEP(*(.image.header))
  . = 0x15e000;
  *(.image.entry) *(.text*) *(.rodata*)
  . = ALIGN(16);
  shim_code_end = .;
  . += 8192;
  stack_top = .;
  image_end = .;
 }
 uboot_start = 4096;
 ASSERT(SIZEOF(.image) < 0x170000, "p5 appendage unexpectedly large")
 /DISCARD/ : { *(.comment) *(.note*) *(.eh_frame*) }
}
