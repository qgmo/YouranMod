10 A$="Youran":B$="Computer"
20 C$=A$+" "+B$
30 PRINT C$;" has ";LEN(C$);" characters"
40 PRINT LEFT$(C$,3);"/";RIGHT$(C$,3);"/";MID$(C$,8,4)
50 PRINT "Position of Comp: ";INSTR(C$,"Comp")
60 PRINT "ASC(""A"") = ";ASC("A");", CHR$66 = ";CHR$66
70 PRINT ;VAL("12")+1;" ";STR$(5)+"!"
80 PRINT STRING$(10,"-")
