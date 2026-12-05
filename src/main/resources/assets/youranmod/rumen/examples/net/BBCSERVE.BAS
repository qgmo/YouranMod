10 D%=65:ON ERROR D%+=1:IF D%>80 THEN PRINT "No NET.BBC":END
20 IF $(TOP-10)<>" YRNET1" THEN OSCLI "LOAD "+CHR$D%+":NET.BBC "+STR$~(TOP-3)
25 ON ERROR OFF:LOMEM=TOP
30 L%=FN_listen(80):IF L%<0 THEN PRINT "Error ";-L%:END
40 E$=CHR$13+CHR$10:N%=0
50 PRINT "Waiting for visitors, any key stops"
60 REPEAT
70   S%=FN_accept(L%)
80   IF S%>0 THEN PROC_serve(S%)
90 UNTIL INKEY(0)>0
100 PROC_close(L%):PRINT "Stopped":END
110 DEF PROC_serve(S%):LOCAL A$,R$
120 REPEAT A$=FN_recv$(S%):R$=RIGHT$(R$+A$,4)
130 UNTIL R$=E$+E$ OR FN_state(S%)<>3
140 N%+=1:PRINT "Visitor ";N%
150 PROC_send(S%,"HTTP/1.0 200 OK"+E$+"Content-Type: text/html"+E$+E$)
160 PROC_send(S%,"<html><body><h1>Hello from a Z80</h1>")
170 PROC_send(S%,"<p>Visitor "+STR$N%+"</p></body></html>"+E$)
180 PROC_close(S%):ENDPROC
