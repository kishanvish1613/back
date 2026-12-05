package com.user.pdfservice.model;

public class StatementUserDetails {
  public String title;
  public String name;
  public String fullName;
  public String accountNumber;
  public String ifsc;
  public double startingBalance;

  public String address;
  public String city;
  public String state;
  public String pincode;
  public String branch;
  public String branchAddress;
  public String phoneNumber;
  public String email;

  public String micr;
  public String branchPhoneNo;
  public String customerRelNo;
  public String pan;
  public String cykr;
  public String ckycr;
  public String accountType;
  public String password;
  public String branchLocation;
  public String branchCode;

  // --- new fields ---
  public String branchEmail;   // Branch Email ID
  public String crn;           // CRN (Kotak)
  public String nomineeName;   // Nominee Name
  public String customerType;  // Customer Type (e.g. Sole Propertary)

  // --- SBI New header fields ---
  public String accountOpenDate;
  public String unclearedAmount;
  public String modBal;
  public String lien;
  public String limit;
  public String monthlyAvgBalance;
  public String interestRate;
  public String drawingPower;
  public String accountStatus;
  public String currency;
}