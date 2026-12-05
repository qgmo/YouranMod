10 A$ = "Youran"
20 B$ = "Computer"
30 C$ = A$ + " " + B$
40 PRINT C$; " has"; LEN(C$); "characters"
50 PRINT LEFT$(C$, 3); "/"; RIGHT$(C$, 3); "/"; MID$(C$, 8, 4)
60 PRINT "Position of Comp:"; INSTR(C$, "Comp")
70 PRINT "ASC of A is"; ASC("A"); "  CHR$(66) is "; CHR$(66)
80 PRINT VAL("12") + 1; STR$(5) + "!"
90 PRINT STRING$(10, "-")
