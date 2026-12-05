10 FOR I = 1 TO 3
20   GOSUB 100
30 NEXT I
40 END
100 REM ---- draw line I ----
110 PRINT "Line"; I; ": "; STRING$(I, "*")
120 RETURN
