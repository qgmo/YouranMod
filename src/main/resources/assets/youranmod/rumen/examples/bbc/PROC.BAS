10 PROC_line(3,"*")
20 PROC_line(5,"=")
30 PRINT "5! = ";FN_fact(5)
40 PRINT "10! = ";FN_fact(10)
50 END
60 DEF PROC_line(N%,C$)
70 LOCAL I%
80 FOR I%=1 TO N%:PRINT C$;:NEXT
90 PRINT
100 ENDPROC
110 DEF FN_fact(N%)
120 IF N%<=1 THEN =1
130 =N%*FN_fact(N%-1)
