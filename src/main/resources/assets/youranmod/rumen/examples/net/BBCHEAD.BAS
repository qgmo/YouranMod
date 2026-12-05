10 D%=65:ON ERROR D%+=1:IF D%>80 THEN PRINT "No NET.BBC":END
20 IF $(TOP-10)<>" YRNET1" THEN OSCLI "LOAD "+CHR$D%+":NET.BBC "+STR$~(TOP-3)
25 ON ERROR OFF:LOMEM=TOP
30 S%=FN_connect("test.yr",80)
40 IF S%<0 THEN PRINT "Cannot connect: ";-S%:END
50 E$=CHR$13+CHR$10
60 PROC_send(S%,"HEAD / HTTP/1.0"+E$+"Host: test.yr"+E$+E$)
70 REPEAT
80   A$=FN_recv$(S%):PRINT A$;
90 UNTIL A$="" AND FN_state(S%)<>3
100 PROC_close(S%)
110 END
