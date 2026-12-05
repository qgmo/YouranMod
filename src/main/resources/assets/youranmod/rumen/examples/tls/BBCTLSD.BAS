10 D%=65:ON ERROR D%+=1:IF D%>80 THEN PRINT "No NET.BBC":END
20 IF $(TOP-10)<>" YRNET1" THEN OSCLI "LOAD "+CHR$D%+":NET.BBC "+STR$~(TOP-3)
25 ON ERROR OFF:LOMEM=TOP
30 L%=FN_listen(443):IF L%<0 THEN PRINT "Error ";-L%:END
40 E$=CHR$13+CHR$10
50 PRINT "Waiting for a visitor on port 443"
60 REPEAT S%=FN_accept(L%):UNTIL S%>0
70 T%=FN_tls_serve:IF T%<0 THEN PRINT "Card error ";-T%:END
80 R$=""
90 REPEAT
100   PROC_tls_pump(T%,S%)
110   R$=RIGHT$(R$+FN_tls_recv$(T%),4)
120 UNTIL R$=E$+E$ OR FN_tls_state(T%)>2
130 PROC_tls_send(T%,"HTTP/1.0 200 OK"+E$+"Content-Type: text/html"+E$+E$)
140 PROC_tls_send(T%,"<html><body><h1>Hello over HTTPS</h1></body></html>"+E$)
150 PROC_tls_close(T%,S%):PROC_close(L%)
160 PRINT "Served one visitor"
170 END
