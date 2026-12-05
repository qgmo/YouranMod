10 REM MYADDR: this computer's address (network card command 00)
20 PUT &60,0
30 FOR I%=0 TO 7:B%=GET(&61):NEXT
40 A$=""
50 FOR I%=0 TO 7
60   H%=GET(&61):L%=GET(&61)
70   A$=A$+STR$~(H%*256+L%)
80   IF I%<7 THEN A$=A$+":"
90 NEXT
100 PRINT A$
