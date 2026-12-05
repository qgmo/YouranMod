; COUNT.ASM - print the digits 0 to 9: MSA -oCOUNT.COM COUNT.ASM
org 0x100
mov cl,10
mov dl,0x30
again:
mov ah,2
int 0x21
inc dl
dec cl
jnz again
mov ah,9
mov dx,crlf
int 0x21
mov ax,0x4c00
int 0x21
crlf db 13,10,0x24
