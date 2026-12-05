10 DIM code% 40
20 FOR pass%=0 TO 2 STEP 2
30   P%=code%
40   [OPT pass%
50   LD B,10
60   .loop
70   PUSH BC
80   LD C,2:LD E,ASC"*"
90   CALL 5
100  POP BC
110  DJNZ loop
120  RET
130  ]
140 NEXT
150 CALL code%
160 PRINT
170 PRINT "Code at &";~code%;", ";P%-code%;" bytes"
