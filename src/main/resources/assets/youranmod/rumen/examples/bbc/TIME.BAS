10 TIME=0
20 PRINT "Press a key within 3 seconds"
30 K%=INKEY(300)
40 IF K%=-1 THEN PRINT "No key" ELSE PRINT "You pressed ";CHR$K%
50 PRINT "Waited about ";TIME DIV 100;" seconds"
