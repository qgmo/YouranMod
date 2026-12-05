/*
 * WHERE.C - ask the locator module for a location proof and show it.
 * Build on the C disk: BUILD WHERE      Run: WHERE site nonce
 * "site" is the web site that wants the proof, "nonce" the one-time
 * number it gave you. The player at the terminal is asked to agree.
 */
#include "stdio.h"

char arg[300];
char buf[1100];

/* INT FBh: AH = function (in ax), CX, DS:SI, ES:DI.
   Returns AX, or -1 when the module reports an error (CF = 1). */
fbh(ax, cx, si, di) int ax, cx, si, di; {
#asm
  push si
  push di
  push es
  push ds
  pop  es
  mov  di,[bp+4]
  mov  si,[bp+6]
  mov  cx,[bp+8]
  mov  ax,[bp+10]
  int  0FBh
  jnc  __fb1
  mov  ax,-1
__fb1:
  pop  es
  pop  di
  pop  si
#endasm
}

/* 1 if INT FBh is the locator module: "YRLOC" 3 bytes after its entry */
haveloc() {
#asm
  push bx
  push es
  xor  ax,ax
  mov  es,ax
  mov  bx,es:[3ECh]
  mov  ax,es:[3EEh]
  mov  es,ax
  xor  ax,ax
  cmp  word ptr es:[bx+3],5259h
  jne  __hl1
  cmp  word ptr es:[bx+5],4F4Ch
  jne  __hl1
  cmp  byte ptr es:[bx+7],43h
  jne  __hl1
  mov  ax,1
__hl1:
  pop  es
  pop  bx
#endasm
}

main(argc, argv) int argc, argv[]; {
  int r, n;
  if (argc != 3) {
    puts("Usage: WHERE site nonce");
    exit(1);
  }
  if (haveloc() == 0) {
    puts("No locator module in this computer");
    exit(1);
  }
  getarg(1, arg, 200, argc, argv);
  n = strlen(arg);
  arg[n] = ' ';
  getarg(2, arg + n + 1, 90, argc, argv);
  if (fbh(0x0100, 0, arg, 0) == -1) {
    puts("The module did not take the request");
    exit(1);
  }
  puts("Waiting for the player to agree ...");
  do {
    r = fbh(0x0F00, 182, 0, 0) & 255;
  } while (r == 0);
  r = fbh(0x0200, 1024, 0, buf);
  if ((r & 255) != 1) {
    printf("No proof, reason %d\n", (r >> 8) & 255);
    exit(1);
  }
  printf("%s", buf);
}
