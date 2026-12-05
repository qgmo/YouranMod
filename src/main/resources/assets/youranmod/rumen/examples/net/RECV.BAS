10 D%=65:ON ERROR D%+=1:IF D%>80 THEN PRINT "No NET.BBC":END
20 IF $(TOP-10)<>" YRNET1" THEN OSCLI "LOAD "+CHR$D%+":NET.BBC "+STR$~(TOP-3)
25 ON ERROR OFF:LOMEM=TOP
30 L%=FN_listen(7000):IF L%<0 THEN PRINT "Error ";-L%:END
40 PRINT "Waiting on port 7000"
50 REPEAT S%=FN_accept(L%):UNTIL S%>0
60 PROC_close(L%):PRINT "Connected"
70 REPEAT
80   A$=FN_recv$(S%):PRINT A$;
90 UNTIL A$="" AND FN_state(S%)<>3
100 PROC_close(S%)
110 PRINT "The sender closed the connection."
120 END
