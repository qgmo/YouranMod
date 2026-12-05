10 REM SERVE.BAS - a very small web server on port 80
20 ON ERROR GOTO 900
30 N = 0
40 C$ = "LISTEN 80": GOSUB 800
50 PRINT "Waiting for a visitor..."
60 OPEN "TCP0" FOR INPUT AS #1
70 LINE INPUT #1, R$
80 LINE INPUT #1, H$: IF H$ <> "" THEN 80
90 N = N + 1: PRINT "Visitor"; N; ": "; R$
100 OPEN "TCP0" FOR OUTPUT AS #2
110 PRINT #2, "HTTP/1.0 200 OK"
120 PRINT #2, "Content-Type: text/html"
130 PRINT #2, ""
140 PRINT #2, "<html><body><h1>Hello</h1>"
150 PRINT #2, "<p>You are visitor number"; N; "</p></body></html>"
160 CLOSE #2
170 CLOSE #1
180 C$ = "CLOSE": GOSUB 800
190 GOTO 40
800 OPEN "TCP0CTL" FOR OUTPUT AS #3: PRINT #3, C$: CLOSE #3: RETURN
900 IF ERR = 61 THEN RESUME
910 IF ERR = 62 THEN RESUME 170
920 PRINT "Error"; ERR; "in line"; ERL: END
