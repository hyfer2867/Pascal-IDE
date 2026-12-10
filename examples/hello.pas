program Hello;
{$mode objfpc}

function Square(Value: Integer): Integer;
begin
  Result := Value * Value;
end;

var
  Number: Integer;
begin
  Number := 7;
  WriteLn('7 × 7 = ', Square(Number));
end.
