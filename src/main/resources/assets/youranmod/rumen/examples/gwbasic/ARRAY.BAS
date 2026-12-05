10 DIM T(6)
20 FOR I = 0 TO 6: READ T(I): NEXT I
30 M = T(0): S = 0
40 FOR I = 0 TO 6
50   S = S + T(I)
60   IF T(I) > M THEN M = T(I)
70 NEXT I
80 PRINT "Highest:"; M
90 PRINT "Average:"; S / 7
100 DATA 12, 15, 9, 20, 18, 11, 14
