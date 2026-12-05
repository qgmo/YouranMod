10 DIM B% 16
20 ?B%=65:B%?1=66:B%?2=13
30 PRINT "Byte: ";?B%;" as text: ";$B%
40 !B%=&12345678
50 PRINT "Word: &";~!B%;"  first byte: &";~?B%
60 $B%="HELLO"
70 PRINT "String: ";$B%;", byte 1 is ";CHR$(B%?1)
80 PRINT "Free memory: ";HIMEM-TOP;" bytes"
