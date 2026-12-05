10 D%=65:ON ERROR D%+=1:IF D%>80 THEN PRINT "No NET.BBC":END
20 IF $(TOP-10)<>" YRNET1" THEN OSCLI "LOAD "+CHR$D%+":NET.BBC "+STR$~(TOP-3)
25 ON ERROR OFF:LOMEM=TOP
30 S%=FN_connect("test.yr",443):IF S%<0 THEN PRINT "Cannot connect: ";-S%:END
40 T%=FN_tls_open("test.yr"):IF T%<0 THEN PRINT "Card error ";-T%:END
50 E$=CHR$13+CHR$10
60 PROC_tls_send(T%,"HEAD / HTTP/1.0"+E$+"Host: test.yr"+E$+E$)
70 REPEAT
80   PROC_tls_pump(T%,S%)
90   PRINT FN_tls_recv$(T%);
100 UNTIL FN_tls_state(T%)>2
110 PRINT FN_tls_recv$(T%);
120 IF FN_tls_state(T%)=6 THEN PRINT "TLS failed, reason ";FN_t(20) DIV 256
130 PROC_tls_close(T%,S%)
140 END
