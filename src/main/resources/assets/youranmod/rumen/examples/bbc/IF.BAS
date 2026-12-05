10 INPUT "How old are you",A%
20 IF A%<13 THEN PRINT "Child" ELSE PRINT "Not a child"
30 CASE TRUE OF
40   WHEN A%<13:PRINT "Primary school"
50   WHEN A%<18:PRINT "Teenager"
60   OTHERWISE:PRINT "Adult"
70 ENDCASE
