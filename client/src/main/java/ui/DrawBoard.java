package ui;

import chess.ChessBoard;
import chess.ChessGame;
import chess.ChessPiece;
import chess.ChessPosition;

import static ui.EscapeSequences.*;

public class DrawBoard {
    public static void draw(ChessBoard board, String playerColor){
        System.out.print(ERASE_SCREEN);

        if(playerColor.equalsIgnoreCase("BLACK")){
            drawBlackPerspective(board);
        }else{
            drawWhitePerspective(board);
        }

        System.out.print(RESET_BG_COLOR + RESET_TEXT_COLOR);
        System.out.println();
    }

    private static void drawBlackPerspective(ChessBoard board) {
        String[] headers = {" h ", " g ", " f ", " e ", " d ", " c ", " b ", " a "};
        drawBoard(board, headers, 1, 8, 1);
    }
    private static void drawWhitePerspective(ChessBoard board) {
        String[] headers = {" a ", " b ", " c ", " d ", " e ", " f ", " g ", " h "};
        drawBoard(board, headers, 8, 1, -1);
    }

    private static void drawBoard(ChessBoard board, String[] headers, int startRow, int endRow, int rowIncrement) {
        drawHeaders(headers);

        for(int row = startRow; row != endRow + rowIncrement; row += rowIncrement){
            System.out.print(SET_BG_COLOR_LIGHT_GREY + SET_TEXT_COLOR_BLACK + " " + row + " ");
            for(int col = 0; col < 8; col ++){
                int actualCol = (headers[0].equals(" a ")) ? col + 1 : 8 - col;

                if((row + actualCol) % 2 != 0){
                    System.out.print(SET_BG_COLOR_WHITE);
                } else {
                    System.out.print(SET_BG_COLOR_BLACK);
                }

                ChessPiece piece = board.getPiece(new ChessPosition(row, actualCol));
                System.out.print(getPieceString(piece));
            }

            System.out.print(SET_BG_COLOR_LIGHT_GREY + SET_TEXT_COLOR_BLACK + " " + row + " " + RESET_BG_COLOR + "\n");
        }

        drawHeaders(headers);
    }

    private static void drawHeaders(String[] headers) {
        System.out.print(SET_BG_COLOR_LIGHT_GREY + SET_TEXT_COLOR_BLACK + "  ");
        for (String h : headers){
            System.out.print(h);
        }
        System.out.print("  " + RESET_BG_COLOR + "\n");
    }

    private static String getPieceString(ChessPiece piece){
        if(piece == null){
            return EMPTY;
        }
        boolean isWhite = piece.getTeamColor() == ChessGame.TeamColor.WHITE;
        String color = isWhite ? SET_TEXT_COLOR_RED : SET_TEXT_COLOR_BLUE;
        return color + switch (piece.getPieceType()) {
            case KING -> isWhite ? WHITE_KING : BLACK_KING;
            case QUEEN -> isWhite ? WHITE_QUEEN : BLACK_QUEEN;
            case BISHOP -> isWhite ? WHITE_BISHOP : BLACK_BISHOP;
            case KNIGHT -> isWhite ? WHITE_KNIGHT : BLACK_KNIGHT;
            case ROOK -> isWhite ? WHITE_ROOK : BLACK_ROOK;
            case PAWN -> isWhite ? WHITE_PAWN : BLACK_PAWN;
        };
    }
}
